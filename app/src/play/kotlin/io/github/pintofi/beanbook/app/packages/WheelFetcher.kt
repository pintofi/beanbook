package io.github.pintofi.beanbook.app.packages

import java.io.File

/**
 * Google Play edition: there is no fetcher here, and that is the point.
 *
 * The expert edition can fetch a Python package the user asks for — numpy and pandas for
 * beangrow's returns reports, say. This edition cannot, and the reason is policy rather than
 * capability: retrieving executable code from anywhere other than the store is what the
 * Device and Network Abuse policy prohibits, and a pure-Python wheel is still executable code
 * (docs/dev/distribution.md 2.1).
 *
 * What keeps the expert version out of this edition is AGP's source-set separation, not the
 * boundary gate: `src/expert` is simply not compiled here. The gate's contribution is
 * different and still real -- it fails the build if a forbidden call or permission appears
 * anywhere the play edition compiles, now including the dependency modules and the merged
 * manifest. Said precisely because the previous wording named a mechanism that does not
 * exist, and a guarantee nobody can point at is worse than none.
 *
 * Every entry point returns a refusal rather than throwing: shared code may ask, and the
 * honest answer to "can you install this?" in this edition is no, not a crash.
 */
class WheelFetcher(
    @Suppress("UNUSED_PARAMETER") root: File,
    @Suppress("UNUSED_PARAMETER") allowed: Boolean,
    @Suppress("UNUSED_PARAMETER") allowNative: Boolean,
    @Suppress("UNUSED_PARAMETER") assets: android.content.res.AssetManager? = null,
) {
    fun resolve(
        names: List<String>,
        @Suppress("UNUSED_PARAMETER") strict: Boolean = true,
    ): Result<Resolution> =
        Result.failure(UnsupportedOperationException(REASON))

    fun install(
        wheels: List<Wheel>,
        @Suppress("UNUSED_PARAMETER") asked: List<String> = emptyList(),
    ): FetchResult = FetchResult.Refused(REASON)

    fun installed(): Set<String> = emptySet()

    fun isProvided(@Suppress("UNUSED_PARAMETER") name: String): Boolean = false

    fun checkUpdates(): Result<List<PackageUpdate>> = Result.failure(UnsupportedOperationException(REASON))

    fun applyUpdates(@Suppress("UNUSED_PARAMETER") updates: List<PackageUpdate>): FetchResult =
        FetchResult.Refused(REASON)

    fun importNames(@Suppress("UNUSED_PARAMETER") wheels: List<Wheel>): List<String> = emptyList()

    fun importNamesOf(@Suppress("UNUSED_PARAMETER") names: Collection<String>): List<String> = emptyList()

    fun keptVersions(): Map<String, String> = emptyMap()

    fun goBack(@Suppress("UNUSED_PARAMETER") name: String): FetchResult = FetchResult.Refused(REASON)

    fun preloadNativeLibraries(): List<String> = emptyList()

    private companion object {
        const val REASON =
            "This edition cannot download packages. The version from the project's own site can."
    }
}
