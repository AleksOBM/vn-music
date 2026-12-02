/**
 * Configuration for tab dragging, preview reordering, and horizontal scrolling.
 */
package io.github.aleksobm.vnmusic.tabs

import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.error.YAMLException
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

data class TabMovementConfig(
    val allowMoveLeft: Boolean = true,
    val allowMoveRight: Boolean = true,
    val maxTabWidthDp: Int = 280,
    val leftCompensationPx: Int = 0,
    val rightCompensationPx: Int = 0,
    val autoScrollEdgePx: Int = 48,
    val autoScrollHiddenThreshold: Float = 0.3f,
    val reorderOverlapThreshold: Float = 0.1f,
    val placementAnimationDurationMillis: Int = 600,
    val reorderPause: Duration = 1080.milliseconds,
    val scrollWheelStepPx: Float = 50f
) {
    init {
        require(autoScrollEdgePx >= 0)
        require(maxTabWidthDp > 0)
        require(autoScrollHiddenThreshold in 0f..1f)
        require(reorderOverlapThreshold in 0f..1f)
        require(placementAnimationDurationMillis >= 0)
        require(reorderPause >= Duration.ZERO)
        require(scrollWheelStepPx >= 0f)
    }
}

enum class ThemeMode {
    LIGHT,
    DARK,
    SYSTEM;

    companion object {
        fun fromYaml(value: Any?): ThemeMode =
            when (value?.toString()?.trim()?.lowercase()) {
                "light" -> LIGHT
                "dark" -> DARK
                "system" -> SYSTEM
                else -> throw IllegalArgumentException(
                    "Theme must be one of: light, dark, system"
                )
            }
    }
}

data class ApplicationConfig(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val tabMovement: TabMovementConfig = TabMovementConfig()
)

object ApplicationConfigLoader {
    private const val EXTERNAL_CONFIG_NAME = "application.yaml"
    private const val DEFAULT_CONFIG_RESOURCE = "/application-defaults.yaml"

    fun load(): ApplicationConfig {
        val defaults = loadYamlResource(DEFAULT_CONFIG_RESOURCE)
        val externalPath = resolveExternalConfigPath()
        if (!Files.isRegularFile(externalPath)) {
            return defaults.toApplicationConfig()
        }

        return try {
            val external = Files.newInputStream(externalPath).use { input ->
                Yaml().load<Any?>(input).asStringMap()
            }
            defaults.toApplicationConfig().withOverrides(external)
        } catch (exception: IOException) {
            warnFallback(externalPath, exception)
            defaults.toApplicationConfig()
        } catch (exception: YAMLException) {
            warnFallback(externalPath, exception)
            defaults.toApplicationConfig()
        } catch (exception: IllegalArgumentException) {
            warnFallback(externalPath, exception)
            defaults.toApplicationConfig()
        }
    }

    private fun loadYamlResource(resourceName: String): Map<String, Any?> {
        val input = ApplicationConfigLoader::class.java.getResourceAsStream(resourceName)
            ?: error("Embedded configuration resource is missing: $resourceName")
        return input.use { Yaml().load<Any?>(it).asStringMap() }
    }

    private fun resolveExternalConfigPath(): Path {
        val codeSource = ApplicationConfigLoader::class.java.protectionDomain.codeSource
        val location = Paths.get(codeSource.location.toURI())
        val directory = if (Files.isRegularFile(location)) {
            location.parent
        } else {
            Paths.get(System.getProperty("user.dir"))
        }
        return directory.resolve(EXTERNAL_CONFIG_NAME)
    }

    private fun warnFallback(path: Path, exception: Exception) {
        System.err.println(
            "Unable to load $path: ${exception.message}. Using embedded defaults."
        )
    }

    private fun Any?.asStringMap(): Map<String, Any?> {
        val map = this as? Map<*, *> ?: return emptyMap()
        return map.entries.associate { entry ->
            entry.key.toString() to entry.value
        }
    }

    private fun Map<String, Any?>.tabs(): Map<String, Any?> =
        this["tabs"].asStringMap()

    private fun Map<String, Any?>.toApplicationConfig(): ApplicationConfig {
        val values = tabs()
        return ApplicationConfig(
            themeMode = ThemeMode.fromYaml(this["theme"] ?: "system"),
            tabMovement = TabMovementConfig(
                allowMoveLeft = values.boolean("allowMoveLeft", true),
                allowMoveRight = values.boolean("allowMoveRight", true),
                maxTabWidthDp = values.int("maxTabWidthDp", 280),
                leftCompensationPx = values.int("leftCompensationPx", 0),
                rightCompensationPx = values.int("rightCompensationPx", 0),
                autoScrollEdgePx = values.int("autoScrollEdgePx", 48),
                autoScrollHiddenThreshold = values.float("autoScrollHiddenThreshold", 0.3f),
                reorderOverlapThreshold = values.float("reorderOverlapThreshold", 0.1f),
                placementAnimationDurationMillis = values.int(
                    "placementAnimationDurationMillis",
                    600
                ),
                reorderPause = values.long("reorderPause", 1080).milliseconds,
                scrollWheelStepPx = values.float("scrollWheelStepPx", 50f)
            )
        )
    }

    private fun ApplicationConfig.withOverrides(
        overrides: Map<String, Any?>
    ): ApplicationConfig {
        val values = overrides.tabs()
        return copy(
            themeMode = overrides["theme"]?.let(ThemeMode::fromYaml) ?: themeMode,
            tabMovement = tabMovement.copy(
                allowMoveLeft = values.boolean("allowMoveLeft", tabMovement.allowMoveLeft),
                allowMoveRight = values.boolean("allowMoveRight", tabMovement.allowMoveRight),
                maxTabWidthDp = values.int("maxTabWidthDp", tabMovement.maxTabWidthDp),
                leftCompensationPx = values.int(
                    "leftCompensationPx",
                    tabMovement.leftCompensationPx
                ),
                rightCompensationPx = values.int(
                    "rightCompensationPx",
                    tabMovement.rightCompensationPx
                ),
                autoScrollEdgePx = values.int(
                    "autoScrollEdgePx",
                    tabMovement.autoScrollEdgePx
                ),
                autoScrollHiddenThreshold = values.float(
                    "autoScrollHiddenThreshold",
                    tabMovement.autoScrollHiddenThreshold
                ),
                reorderOverlapThreshold = values.float(
                    "reorderOverlapThreshold",
                    tabMovement.reorderOverlapThreshold
                ),
                placementAnimationDurationMillis = values.int(
                    "placementAnimationDurationMillis",
                    tabMovement.placementAnimationDurationMillis
                ),
                reorderPause = values.long(
                    "reorderPause",
                    tabMovement.reorderPause.inWholeMilliseconds
                ).milliseconds,
                scrollWheelStepPx = values.float(
                    "scrollWheelStepPx",
                    tabMovement.scrollWheelStepPx
                )
            )
        )
    }

    private fun Map<String, Any?>.int(key: String, default: Int): Int =
        this[key].numberValue()?.toInt() ?: default

    private fun Map<String, Any?>.long(key: String, default: Long): Long =
        this[key].numberValue()?.toLong() ?: default

    private fun Map<String, Any?>.float(key: String, default: Float): Float =
        this[key].numberValue()?.toFloat() ?: default

    private fun Map<String, Any?>.boolean(key: String, default: Boolean): Boolean =
        when (val value = this[key]) {
            is Boolean -> value
            is String -> value.toBooleanStrictOrNull() ?: default
            else -> default
        }

    private fun Any?.numberValue(): Number? =
        this as? Number ?: (this as? String)?.toDoubleOrNull()
}
