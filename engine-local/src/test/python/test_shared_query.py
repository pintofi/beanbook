"""The query page of a shared ledger, over the real share server.

Run from the repository root:

    python3 -m unittest discover -s engine-local/src/test/python -v
"""

import http.client
import sys
import tempfile
import unittest
from pathlib import Path
from urllib.parse import urlencode

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "main" / "python"))

import engine  # noqa: E402
import sharing  # noqa: E402

PASSWORD = "correct-horse"


class SharedQueryTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.dir = Path(folder.name)
        self.kept = self.dir / "kept.txt"
        self.kept.write_text("keep me\n", encoding="utf-8")
        main = self.dir / "main.beancount"
        main.write_text(
            f'2024-01-01 open Assets:Cash\n2024-01-01 query "saved" ".output {self.kept}"\n', encoding="utf-8"
        )
        started = dict(part.split("=", 1) for part in engine.start(str(main), "token").split())
        self.addCleanup(engine.stop)
        self.slug = started["slug"]
        shared = engine.share_start("127.0.0.1", 0, "hmw", sharing.hash_password(PASSWORD, iterations=1000))
        self.port = int(shared.rsplit("=", 1)[1])
        status, headers, _ = self.request(
            "POST", sharing.LOGIN_PATH, urlencode({"username": "hmw", "password": PASSWORD})
        )
        self.assertEqual(303, status)
        self.cookie = headers["Set-Cookie"].split(";")[0]

    def request(self, method, path, body=None, cookie=""):
        connection = http.client.HTTPConnection("127.0.0.1", self.port, timeout=30)
        try:
            connection.request(method, path, body=body, headers={"Cookie": cookie})
            response = connection.getresponse()
            return response.status, dict(response.getheaders()), response.read().decode("utf-8", "replace")
        finally:
            connection.close()

    def query(self, route, text):
        return self.request("GET", f"/{self.slug}/{route}?{urlencode({'query_string': text})}", cookie=self.cookie)

    def test_the_query_page_cannot_write_a_file(self):
        new = self.dir / "new.txt"
        for route in ("api/query", "download-query/query_result.csv"):
            for text in (f".output {self.kept}", f"output {self.kept}", f".output {new}", ".run saved", "run saved"):
                with self.subTest(route=route, query=text):
                    self.query(route, text)
                    self.assertEqual("keep me\n", self.kept.read_text(encoding="utf-8"))
                    self.assertFalse(new.exists())
        # And the page still answers queries afterwards.
        status, _, body = self.query("api/query", "SELECT 1 + 1")
        self.assertEqual(200, status, body)

    def test_the_query_page_cannot_open_a_file(self):
        missing = self.dir / "nothing.csv"
        for route in ("api/query", "download-query/query_result.csv"):
            # The same answer either way, so it does not say whether a file is there.
            answers = []
            for path in (self.kept, missing):
                status, _, body = self.query(route, f"CREATE TABLE t (a str) USING 'csv:{path}'")
                self.assertNotIn("No such file", body)
                answers.append((status, body))
            self.assertEqual(answers[0], answers[1])
        for command in (".errors", ".parse SELECT 1"):
            status, _, body = self.query("api/query", command)
            self.assertEqual(200, status, body)
            self.assertIn("Doesn't do anything", body)
        status, _, body = self.query("api/query", f"CREATE TABLE t (a str) USING 'csv:{missing}'")
        self.assertIn("Doesn't do anything", body)


if __name__ == "__main__":
    unittest.main()
