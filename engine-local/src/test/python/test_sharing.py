"""Sharing Reports on the network, behind a sign-in.

Run from the repository root:

    ~/tools/bc-desktop/bin/python3 -m unittest discover -s engine-local/src/test/python -v

The gate is tested as WSGI, with no socket: every property that keeps other people out is a
decision it makes about a request, and a request is a dictionary.
"""

import io
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "main" / "python"))

import sharing  # noqa: E402

HOST = "192.168.1.20:8467"


def app(environ, start_response):
    start_response("200 OK", [("Content-Type", "text/plain")])
    return [b"the ledger"]


class Clock:
    def __init__(self):
        self.now = 1000.0

    def __call__(self):
        return self.now


class LoginGateTest(unittest.TestCase):
    def setUp(self):
        self.clock = Clock()
        self.gate = sharing.LoginGate(
            app, "hmw", sharing.hash_password("correct horse", iterations=1000), now=self.clock
        )
        self.gate.expected_hosts = {HOST}

    def call(self, path="/", method="GET", client="192.168.1.30", host=HOST, cookie="", body=b"", accept="text/html"):
        environ = {
            "REQUEST_METHOD": method,
            "PATH_INFO": path,
            "REMOTE_ADDR": client,
            "HTTP_HOST": host,
            "HTTP_ACCEPT": accept,
            "HTTP_COOKIE": cookie,
            "CONTENT_LENGTH": str(len(body)),
            "wsgi.input": io.BytesIO(body),
        }
        seen = {}

        def start_response(status, headers):
            seen["status"] = status
            seen["headers"] = dict(headers)

        payload = b"".join(self.gate(environ, start_response))
        return seen["status"], seen["headers"], payload

    def sign_in(self, password="correct horse", username="hmw", client="192.168.1.30"):
        body = f"username={username}&password={password.replace(' ', '+')}".encode()
        return self.call(sharing.LOGIN_PATH, method="POST", body=body, client=client)

    def session_cookie(self):
        status, headers, _ = self.sign_in()
        self.assertTrue(status.startswith("303"), status)
        return headers["Set-Cookie"].split(";")[0]

    def test_nothing_without_signing_in(self):
        status, headers, body = self.call()
        self.assertTrue(status.startswith("303"))
        self.assertEqual(sharing.LOGIN_PATH, headers["Location"])
        self.assertNotIn(b"the ledger", body)

    def test_an_api_call_without_signing_in_is_refused(self):
        status, _, body = self.call("/ledger/api/changed", accept="application/json")
        self.assertTrue(status.startswith("401"))
        self.assertNotIn(b"the ledger", body)

    def test_signing_in_gives_a_session_that_opens_the_ledger(self):
        cookie = self.session_cookie()
        status, _, body = self.call(cookie=cookie)
        self.assertTrue(status.startswith("200"))
        self.assertEqual(b"the ledger", body)

    def test_a_signed_in_browser_can_read_but_not_write(self):
        cookie = self.session_cookie()
        for method in ("POST", "PUT", "DELETE", "PATCH"):
            status, headers, body = self.call("/ledger/api/source", method=method, cookie=cookie, body=b"{}")
            self.assertTrue(status.startswith("405"), (method, status))
            self.assertEqual("GET, HEAD, OPTIONS", headers["Allow"])
            self.assertNotIn(b"the ledger", body)
        for method in ("GET", "HEAD", "OPTIONS"):
            status, _, _ = self.call("/ledger/api/changed", method=method, cookie=cookie)
            self.assertTrue(status.startswith("200"), (method, status))

    def test_a_negative_content_length_does_not_make_the_login_read_everything(self):
        class Watching(io.BytesIO):
            def read(self, size=-1):
                assert size is not None and size >= 0, f"read({size}) would read the whole request"
                return super().read(size)

        environ = {
            "REQUEST_METHOD": "POST",
            "PATH_INFO": sharing.LOGIN_PATH,
            "REMOTE_ADDR": "192.168.1.30",
            "HTTP_HOST": HOST,
            "CONTENT_LENGTH": "-1",
            "wsgi.input": Watching(b"username=x&password=y"),
        }
        status = {}
        self.gate(environ, lambda s, h: status.setdefault("status", s))
        self.assertTrue(status["status"].startswith("401"), status)

    def test_the_session_cookie_is_http_only_and_same_site_strict(self):
        _, headers, _ = self.sign_in()
        self.assertIn("HttpOnly", headers["Set-Cookie"])
        self.assertIn("SameSite=Strict", headers["Set-Cookie"])

    def test_a_wrong_password_is_refused(self):
        status, headers, _ = self.sign_in(password="wrong")
        self.assertTrue(status.startswith("401"))
        self.assertNotIn("Set-Cookie", headers)

    def test_a_wrong_username_is_refused(self):
        status, _, _ = self.sign_in(username="someone")
        self.assertTrue(status.startswith("401"))

    def test_a_made_up_session_is_refused(self):
        status, _, _ = self.call(cookie=f"{sharing.SESSION_COOKIE}=guessed")
        self.assertTrue(status.startswith("303"))

    def test_a_public_address_is_refused_even_with_a_session(self):
        cookie = self.session_cookie()
        status, _, body = self.call(cookie=cookie, client="8.8.8.8")
        self.assertTrue(status.startswith("403"))
        self.assertNotIn(b"the ledger", body)

    def test_a_different_host_header_is_refused(self):
        # DNS rebinding: a page on evil.example resolving to this address.
        cookie = self.session_cookie()
        status, _, _ = self.call(cookie=cookie, host="evil.example:8467")
        self.assertTrue(status.startswith("403"))

    def test_a_name_only_a_private_network_resolves_is_accepted(self):
        cookie = self.session_cookie()
        port = HOST.rpartition(":")[2]
        for name in ("pixel.home.arpa", "Pixel.Home.Arpa.", "pixel.local", "pixel.lan", "pixel", "pixel.internal"):
            status, _, _ = self.call(cookie=cookie, host=f"{name}:{port}")
            self.assertTrue(status.startswith("200"), f"{name}: {status}")

    def test_a_name_on_the_public_internet_is_refused_even_dressed_as_a_private_one(self):
        # DNS rebinding needs a name the attacker owns, and an attacker owns only public ones.
        cookie = self.session_cookie()
        port = HOST.rpartition(":")[2]
        for name in (
            "evil.example", "home.arpa.evil.example", "evil-home.arpa", "pixel.local.evil.example",
            "192.168.1.99", "10.0.0.1", "a b.local", "-x.lan", "x..lan", "",
        ):
            status, _, _ = self.call(cookie=cookie, host=f"{name}:{port}")
            self.assertTrue(status.startswith("403"), f"{name!r}: {status}")

    def test_a_private_name_on_the_wrong_port_is_refused(self):
        cookie = self.session_cookie()
        status, _, _ = self.call(cookie=cookie, host="pixel.home.arpa:9999")
        self.assertTrue(status.startswith("403"), status)
        status, _, _ = self.call(cookie=cookie, host="pixel.home.arpa")
        self.assertTrue(status.startswith("403"), status)

    def test_a_private_name_still_needs_the_sign_in(self):
        port = HOST.rpartition(":")[2]
        status, _, _ = self.call(host=f"pixel.home.arpa:{port}", accept="application/json")
        self.assertTrue(status.startswith("401"), status)

    def test_importers_cannot_be_run_from_a_shared_page(self):
        cookie = self.session_cookie()
        for path in ("/hmw/api/extract", "/hmw/api/extract/", "/hmw/api/imports", "/hmw/api/imports/"):
            status, _, _ = self.call(path=path, cookie=cookie)
            self.assertTrue(status.startswith("403"), f"{path}: {status}")

    def test_repeated_failures_lock_the_address_out(self):
        for _ in range(sharing.FAILURES_BEFORE_LOCKOUT):
            self.sign_in(password="wrong")
        status, _, _ = self.sign_in()  # right password, but locked
        self.assertTrue(status.startswith("429"), status)
        # Another device is not punished for this one.
        status, _, _ = self.sign_in(client="192.168.1.31")
        self.assertTrue(status.startswith("303"), status)

    def test_the_lockout_ends_and_then_doubles(self):
        for _ in range(sharing.FAILURES_BEFORE_LOCKOUT):
            self.sign_in(password="wrong")
        self.clock.now += sharing.FIRST_LOCKOUT_SECONDS + 1
        for _ in range(sharing.FAILURES_BEFORE_LOCKOUT):
            self.sign_in(password="wrong")
        self.clock.now += sharing.FIRST_LOCKOUT_SECONDS + 1
        status, _, _ = self.sign_in()
        self.assertTrue(status.startswith("429"), "the second lockout did not last longer")

    def test_signing_out_ends_the_session(self):
        cookie = self.session_cookie()
        self.call(sharing.LOGOUT_PATH, cookie=cookie)
        status, _, _ = self.call(cookie=cookie)
        self.assertTrue(status.startswith("303"))

    def test_an_idle_session_expires(self):
        cookie = self.session_cookie()
        self.clock.now += sharing.SESSION_IDLE_SECONDS + 1
        status, _, _ = self.call(cookie=cookie)
        self.assertTrue(status.startswith("303"))

    def test_stopping_signs_everyone_out(self):
        cookie = self.session_cookie()
        self.gate.end_all_sessions()
        status, _, _ = self.call(cookie=cookie)
        self.assertTrue(status.startswith("303"))


class EditGateTest(unittest.TestCase):
    """With "Can edit", a signed-in browser may save in the editor, on those routes and no others."""

    SOURCE = "/ledger/api/source"

    def setUp(self):
        self.clock = Clock()
        self.seen = []

        def recording(environ, start_response):
            self.seen.append(environ.get("beanbook.via"))
            return app(environ, start_response)

        self.gate = sharing.LoginGate(
            recording, "hmw", sharing.hash_password("correct horse", iterations=1000),
            now=self.clock, allow_edits=True, slug="ledger",
        )
        self.gate.expected_hosts = {HOST}
        self.cookie = self.sign_in()

    def call(self, path="/", method="GET", client="192.168.1.30", cookie=None, headers=None, body=b""):
        environ = {
            "REQUEST_METHOD": method, "PATH_INFO": path, "REMOTE_ADDR": client, "HTTP_HOST": HOST,
            "HTTP_ACCEPT": "text/html", "HTTP_COOKIE": self.cookie if cookie is None else cookie,
            "CONTENT_LENGTH": str(len(body)), "wsgi.input": io.BytesIO(body),
        }
        environ.update(headers or {})
        seen = {}

        def start_response(status, response_headers):
            seen["status"] = status

        b"".join(self.gate(environ, start_response))
        return seen["status"]

    def sign_in(self, client="192.168.1.30"):
        environ = {
            "REQUEST_METHOD": "POST", "PATH_INFO": sharing.LOGIN_PATH, "REMOTE_ADDR": client,
            "HTTP_HOST": HOST, "HTTP_ACCEPT": "text/html", "HTTP_COOKIE": "",
        }
        body = b"username=hmw&password=correct+horse"
        environ.update({"CONTENT_LENGTH": str(len(body)), "wsgi.input": io.BytesIO(body)})
        seen = {}
        self.gate(environ, lambda status, headers: seen.update(headers=dict(headers)))
        return seen["headers"]["Set-Cookie"].split(";")[0]

    def write(self, path=None, method="PUT", **headers):
        sent = {
            "HTTP_ORIGIN": "http://" + HOST, "CONTENT_TYPE": "application/json", "HTTP_SEC_FETCH_SITE": "same-origin",
        }
        sent.update(headers)
        sent = {k: v for k, v in sent.items() if v is not None}
        return self.call(path or self.SOURCE, method=method, headers=sent, body=b"{}")

    def test_a_save_from_the_page_itself_goes_through_and_is_marked_as_shared(self):
        self.assertTrue(self.write().startswith("200"))
        self.assertEqual(["share"], self.seen)

    def test_the_formatter_is_allowed_too(self):
        self.assertTrue(self.write("/ledger/api/format_source").startswith("200"))

    def test_reading_is_unchanged(self):
        self.assertTrue(self.call("/ledger/journal/").startswith("200"))
        self.assertEqual([None], self.seen)

    def test_a_missing_or_foreign_origin_is_refused(self):
        self.assertTrue(self.write(HTTP_ORIGIN=None).startswith("403"))
        self.assertTrue(self.write(HTTP_ORIGIN="http://evil.example").startswith("403"))
        self.assertEqual([], self.seen)

    def test_a_cross_site_request_is_refused_and_a_missing_header_is_not(self):
        self.assertTrue(self.write(HTTP_SEC_FETCH_SITE="cross-site").startswith("403"))
        self.assertTrue(self.write(HTTP_SEC_FETCH_SITE=None).startswith("200"))

    def test_only_json_is_accepted(self):
        self.assertTrue(self.write(CONTENT_TYPE="text/plain").startswith("415"))
        self.assertTrue(self.write(CONTENT_TYPE="application/x-www-form-urlencoded").startswith("415"))
        self.assertTrue(self.write(CONTENT_TYPE="application/json; charset=utf-8").startswith("200"))

    def test_a_write_with_no_stated_size_or_too_large_is_refused(self):
        self.assertTrue(self.write(HTTP_TRANSFER_ENCODING="chunked").startswith("413"))
        self.assertTrue(self.write(CONTENT_LENGTH=str(sharing.MAX_WRITE_BYTES + 1)).startswith("413"))
        self.assertTrue(self.write(CONTENT_LENGTH="").startswith("413"))

    def test_what_stays_off_the_network_is_refused(self):
        for method, path in [
            ("PUT", "/ledger/api/add_document"), ("PUT", "/ledger/api/move"),
            ("DELETE", "/ledger/api/document"), ("PUT", "/ledger/api/upload_import_file"),
            ("PUT", "/ledger/api/attach_document"),
            ("POST", "/ledger/extension/Thing/run"), ("PUT", "/ledger/extension/Thing/run"),
            ("PUT", "/other/api/source"), ("PUT", "/ledger/api/source/"), ("POST", self.SOURCE),
            ("DELETE", self.SOURCE), ("POST", "/ledger/api/add_entries"),
        ]:
            self.assertTrue(self.write(path, method=method).startswith("405"), (method, path))
        self.assertEqual([], self.seen)

    def test_an_entry_can_be_edited_deleted_and_added_from_the_page(self):
        self.assertTrue(self.write("/ledger/api/source_slice").startswith("200"))
        self.assertTrue(self.write("/ledger/api/add_entries").startswith("200"))
        self.assertTrue(
            self.call(
                "/ledger/api/source_slice", method="DELETE",
                headers={"HTTP_ORIGIN": "http://" + HOST, "HTTP_SEC_FETCH_SITE": "same-origin"},
            ).startswith("200")
        )

    def test_a_delete_carries_no_body_and_needs_the_same_origin(self):
        self.assertTrue(self.write("/ledger/api/source_slice", method="DELETE").startswith("413"))
        self.assertTrue(self.call("/ledger/api/source_slice", method="DELETE").startswith("403"))

    def test_importers_stay_refused(self):
        self.assertTrue(self.write("/ledger/api/extract").startswith("403"))

    def test_a_session_used_from_another_address_is_not_signed_in(self):
        self.assertTrue(self.call("/ledger/journal/", client="192.168.1.31").startswith("303"))
        self.assertTrue(self.call("/ledger/journal/").startswith("200"))

    def test_a_session_that_can_write_expires_sooner(self):
        self.clock.now += sharing.EDIT_SESSION_IDLE_SECONDS + 1
        self.assertTrue(self.call("/ledger/journal/").startswith("303"))

    def test_a_session_that_can_write_ends_after_its_longest_life_however_busy(self):
        for _ in range(17):
            self.clock.now += 29 * 60
            self.call("/ledger/journal/")
        self.assertTrue(self.call("/ledger/journal/").startswith("303"))

    def test_without_the_choice_a_write_is_refused_as_read_only(self):
        gate = sharing.LoginGate(app, "hmw", sharing.hash_password("x" * 8, iterations=1000), now=self.clock)
        gate.expected_hosts = {HOST}
        self.assertTrue(gate.allow_edits is False)

    def test_the_sign_in_page_says_editing_is_allowed(self):
        environ = {
            "REQUEST_METHOD": "GET", "PATH_INFO": sharing.LOGIN_PATH, "REMOTE_ADDR": "192.168.1.30",
            "HTTP_HOST": HOST,
        }
        page = b"".join(self.gate(environ, lambda *a: None))
        self.assertIn(b"This share allows editing.", page)


class PasswordHashTest(unittest.TestCase):
    def test_round_trip(self):
        stored = sharing.hash_password("s3cret pass", iterations=1000)
        self.assertTrue(sharing.check_password("s3cret pass", stored))
        self.assertFalse(sharing.check_password("s3cret pas", stored))

    def test_a_malformed_hash_never_matches(self):
        self.assertFalse(sharing.check_password("", "nonsense"))
        self.assertFalse(sharing.check_password("", "md5$1$00$00"))

    def test_matches_the_kotlin_format(self):
        # PBKDF2-HMAC-SHA256, 1000 rounds, salt 00..0f, password "pw": the value the app's
        # SharingSettings computes, fixed here so the two sides cannot drift apart.
        stored = sharing.hash_password("pw", salt=bytes(range(16)), iterations=1000)
        self.assertEqual(
            stored.split("$")[:3], ["pbkdf2_sha256", "1000", bytes(range(16)).hex()]
        )
        self.assertTrue(sharing.check_password("pw", stored))


class StartTest(unittest.TestCase):
    def test_refuses_a_public_address(self):
        with self.assertRaises(ValueError):
            sharing.start(app, "8.8.8.8", 0, "u", sharing.hash_password("p", iterations=1000))

    def test_refuses_without_a_password(self):
        with self.assertRaises(ValueError):
            sharing.start(app, "127.0.0.1", 0, "u", "")


if __name__ == "__main__":
    unittest.main()
