package io.github.pintofi.beanbook.engine.local;

import io.github.pintofi.beanbook.engine.local.IFavaWriteSink;

/**
 * The arm's-length interface to the Beancount engine, which runs in its own process
 *.
 *
 * Every method returns a short string. Anything that could be large — a ledger summary,
 * or the content of an edited file — is written to a caller-supplied path in the app's
 * own cache directory and only the path crosses Binder, because a 7.7 MB ledger would
 * exceed the ~1 MB transaction limit.
 */
interface IEngineService {

    /** Starts Fava on loopback. Returns "port=<n> slug=<s> …". */
    /**
     * @param pluginDirs comma-separated directories to make importable while Fava is served.
     *   Without this a Fava extension installed through the app is invisible to Fava, which
     *   reports `No module named …` and 404s the extension's route — the parse path took
     *   plugin directories from the beginning and the serving path never did
     *  .
     */
    String startEngine(String ledgerPath, String token, String pluginDirs);

    /**
     * Where the file editor's save goes. Set again after every engine start: a restarted process
     * has no sink, and without one an editor save is refused rather than written here.
     */
    void setWriteSink(IFavaWriteSink sink);

    /** Stops the server and joins its non-daemon threads. Stops sharing too. */
    String stopEngine();

    /**
     * Serves the running Fava to other devices on the network, behind a sign-in.
     *
     * @param host the device's own address on the Wi-Fi network; refused unless private.
     * @param passwordHash "pbkdf2_sha256$<iterations>$<salt hex>$<hash hex>". The password
     *   itself never crosses into the engine process.
     * @param allowEdits whether a signed-in browser may also save in Fava's editor. Read only
     *   unless this is true, and the app never remembers it.
     * @return "host=<h> port=<n>", or "error: …".
     */
    String startSharing(String host, int port, String username, String passwordHash, boolean allowEdits);

    /** Stops sharing and signs every device out. */
    String stopSharing();

    /**
     * Stops the server and ends the engine process.
     *
     * Not `oneway`: a one-way call returns before the kill happens, and the caller then
     * binds the process that is still on its way out and is told the engine is already
     * running. Blocking means the transaction fails with a dead binder, which is the honest
     * signal that the process has gone.
     *
     * The point is the interpreter: Python caches every module it has imported, so a package
     * fetched after start is not importable in a process that has already looked for it, and
     * an upgraded one keeps its old code. Only a new process reads the new files. Nothing in
     * this process writes to a project, so there is nothing to lose by ending it.
     */
    void quitProcess();

    /** The engine process's pid, so a caller can tell a restarted process from the old one. */
    int processPid();

    /** "python=3.13.1 beancount=3.2.3 fava=1.30.15 …", for manifests and diagnostics. */
    String engineVersions();

    /** Writes the ledger summary as JSON to outPath. Returns "ok" or "error: …". */
    /**
     * @param pluginDirs comma-separated directories to make importable while Beancount
     *   loads. Empty means no user plugins, which is also the fast path: the bridge guard
     *   is only installed when there is user code to guard.
     * @param allowBridge the edition's policy, decided on the app side.
     */
    /**
     * @param dateFrom,dateTo an inclusive ISO date range, or empty for unbounded. Applied to
     *   the entries before anything is computed from them, as Fava's time filter is, so the
     *   balances and the journal describe the same period. Prices come from the whole file
     *   regardless: a rate published earlier still values a holding inside the range.
     */
    String inspectToFile(String ledgerPath, int journalLimit, String outPath,
                         String pluginDirs, boolean allowBridge,
                         String dateFrom, String dateTo);

    /**
     * Applies Fava's own filter (`AdvancedFilter`) to the entries a load of this ledger produces,
     * and writes to outPath which transactions it keeps, as positions in the journal inspectToFile
     * returns for the same dateFrom and dateTo. Returns "ok" or "error: …"; a filter Fava cannot read
     * is not an error here, it is an answer in the file.
     */
    String filterToFile(String ledgerPath, String outPath, String pluginDirs, boolean allowBridge,
                        String dateFrom, String dateTo, String filter);

    /**
     * The ledger as Fava shows it through a time period, text, tags and links, and amounts, written as
     * JSON to outPath. Returns "ok" or "error: …"; an input Fava cannot use is an answer in the file, not an
     * error.
     */
    String viewToFile(String ledgerPath, String outPath, String pluginDirs, boolean allowBridge,
                      String time, String text, String tags, String amount);

    /** Re-parses a project. Returns the validation JSON (bounded: 50 errors max). */
    /**
     * Imports user plugins. Runs here, not in the app process: plugin code is Python, and
     * Python lives on this side of the boundary (docs/dev/architecture.md 7.1).
     */
    String loadPlugins(String pluginDir, String modules, boolean allowBridge,
                       String journalPath, String journalLabel);

    /**
     * Imports [modules] from [pluginDir] as a fresh copy and leaves the process as it was: what an
     * update is checked with before it is kept. Same answer as loadPlugins.
     */
    String probePlugins(String pluginDir, String modules, boolean allowBridge);

    /** Runs one user script with a deadline. [handle] is what cancelScript cancels. */
    /**
     * @param pluginDirs the same directories a ledger load gets: the plugins the user turned
     *   on, and the packages they fetched. Without them a script can only import what the app
     *   bundles, which made fetching a module it asked for look like it had done nothing.
     * @param liveDir the folder the script's output is written to as it prints, which the app reads
     *   while the script runs. Python's own temporary folder is inside the app's cache folder
     *   rather than the cache folder itself, so the app says where instead of both guessing.
     */
    String runScript(String scriptPath, String ledgerPath, double timeoutSeconds,
                     boolean allowBridge, String handle, String pluginDirs, String liveDir);

    /**
     * Asks a running script to stop.
     *
     * A separate transaction on purpose: runScript occupies a binder thread for as long as
     * the script runs, and a cancel queued behind it would arrive after it had finished.
     */
    void cancelScript(String handle);

    /** Loads the ledger as the screens do, with the plugins in [pluginDirs] under the edition's bridge rule. */
    String validate(String mainFile, String pluginDirs, boolean allowBridge);

    /**
     * Whether the text in afterPath, taking the place of that in beforePath as the file filename, adds or
     * alters include, plugin, option, document or Fava settings lines. Returns "yes" or "no".
     */
    String controlChange(String beforePath, String afterPath, String filename);

    /**
     * Computes edited file content without writing to the project, and puts it at
     * outPath. op is "replace" or "delete".
     */
    String transformToFile(String op, String filePath, int fromLine, int toLine, String newText, String outPath);

    /**
     * Parses the text in textPath alone, as the file reportFilename, and writes the syntax errors it
     * finds as JSON to outPath. Returns "ok" or "error: ...".
     */
    String checkSourceToFile(String textPath, String reportFilename, String mainFile, String outPath);
}
