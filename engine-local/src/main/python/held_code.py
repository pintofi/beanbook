"""Keeps the code that arrived with a ledger from running until the person allows it.

An import or a restore leaves ``plugins/code-held`` in the ledger's folder (docs/dev/threat-model.md 3.6a).
While it is there, only the plugins and extensions that ship with Beancount and Fava run. The mark is read
on every load, since the folder can be replaced under a running engine.
"""

from __future__ import annotations

import ast
import os
import re
import sys
from pathlib import Path

MARK = os.path.join("plugins", "code-held")
_BUNDLED = ("beancount.", "fava.")
# A setting some bundled plugins `eval`: safe as a literal, a word or an account name.
_PLAIN = re.compile(r"[\w:.\- ]*\Z")
REFUSAL = "Off until you allow this ledger's code."


def is_held(main_file) -> bool:
    """Whether the ledger in this file, or this folder, or one above it, is marked."""
    folder = os.path.abspath(str(main_file))
    while True:
        # `os.path.isfile`: `Path.is_file` raises on a folder that may not be read.
        if os.path.isfile(os.path.join(folder, MARK)):
            return True
        above = os.path.dirname(folder)
        if above == folder:
            return False
        folder = above


def _harmless(plugin) -> bool:
    name, config = plugin
    if not name.startswith(_BUNDLED):
        return False
    if config is None or _PLAIN.match(config):
        return True
    try:
        ast.literal_eval(config.strip())
    except (ValueError, SyntaxError, TypeError, MemoryError, RecursionError):
        return False
    return True


def _strip(options_map) -> None:
    """Takes the ledger's own code out of what is about to run."""
    for directory in options_map.get("pythonpath") or []:
        while directory in sys.path:
            sys.path.remove(directory)
    options_map["pythonpath"] = []
    left = [name for name, config in options_map["plugin"] if not _harmless((name, config))]
    options_map["beanbook_held"] = options_map.get("beanbook_held", []) + left
    options_map["plugin"] = [plugin for plugin in options_map["plugin"] if _harmless(plugin)]


_AGGREGATE = None


def install() -> None:
    """Guards Beancount's loader. Safe to call again."""
    global _AGGREGATE
    if _AGGREGATE is not None:
        return
    from beancount import loader

    _AGGREGATE = loader.aggregate_options_map

    def aggregate(options_map, other_options_map):
        result = _AGGREGATE(options_map, other_options_map)
        if is_held(result["filename"]):
            _strip(result)
        return result

    loader.aggregate_options_map = aggregate

    transform = loader.run_transformations

    def run_transformations(entries, parse_errors, options_map, log_timings):
        # Asked again: a restore may have replaced the folder since the options were read.
        if is_held(options_map["filename"]):
            _strip(options_map)
        return transform(entries, parse_errors, options_map, log_timings)

    loader.run_transformations = run_transformations


def names(entries, options_map) -> list:
    """What was left out, for the screen: plugins, then extensions and import settings."""
    from beancount.core.data import Custom

    found = list(options_map.get("beanbook_held", []))
    for entry in entries:
        if not isinstance(entry, Custom):
            continue
        values = [str(value.value) for value in entry.values]
        if entry.type == "fava-extension" and values and not values[0].startswith("fava.ext."):
            found.append(values[0])
        elif entry.type == "fava-option" and values[:1] == ["import-config"] and len(values) > 1:
            found.append(values[1])
    return list(dict.fromkeys(found))


_FAVA = False


def guard_fava() -> None:
    """Guards what Fava runs by itself, and what it serves as a document. Safe to call again."""
    global _FAVA
    if _FAVA:
        return
    _FAVA = True

    import fava
    import fava.application
    import fava.core.extensions
    import fava.json_api
    from fava.core.ingest import IngestModule
    from fava.ext import FavaExtensionError

    find = fava.core.extensions.find_extensions

    def find_extensions(base_path, name):
        if is_held(base_path):
            if not name.startswith("fava.ext."):
                return [], [FavaExtensionError(None, f'Importing module "{name}" failed.\nError: "{REFUSAL}"', None)]
            # Fava puts this folder first on the import path: never the held ledger's, even for its own names.
            base_path = Path(fava.__file__).resolve().parent.parent
        added = sys.path.count(str(base_path))
        try:
            return find(base_path, name)
        finally:
            # Fava leaves the folder there when the import fails, for every later import to find.
            if sys.path.count(str(base_path)) > added:
                sys.path.remove(str(base_path))

    fava.core.extensions.find_extensions = find_extensions

    load_file = IngestModule.load_file

    def load_import_settings(self):
        if is_held(self.ledger.beancount_file_path):
            self.errors = ()
            self.loaded_config = None
            return
        load_file(self)

    IngestModule.load_file = load_import_settings

    def is_document_or_import_file(filename, ledger):
        path = Path(filename).resolve()
        # The mark is not a receipt: deleting or moving it would allow the code.
        if path.name == "code-held" and path.parent.name == "plugins":
            return False
        if any(filename == d.filename for d in ledger.all_entries_by_type.Document):
            return True
        # Whole folders: Fava compares the text, so "inbox" also matched "inbox-private".
        return any(path.is_relative_to(ledger.join_path(d).resolve()) for d in ledger.fava_options.import_dirs)

    fava.application.is_document_or_import_file = is_document_or_import_file
    fava.json_api.is_document_or_import_file = is_document_or_import_file
