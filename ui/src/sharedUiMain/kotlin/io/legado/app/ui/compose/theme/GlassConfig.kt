package io.legado.app.ui.compose.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import io.legado.app.help.file.AppFilesDirs
import io.legado.app.help.storage.BackupFileOps
import io.legado.app.utils.ColorUtils
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 自研液态玻璃的全部可调参数。
 *
 * 默认值严格对齐 3.26.12215 当前观感；JSON 配置集中落盘到应用 filesDir 下的
 * [GlassConfigStore.fileName]，修改参数时直接改这个文件即可（App 内也有可视化设置页）。
 */
@Serializable
data class LiquidGlassConfig(
    val version: Int = 2,
    val global: GlobalGlassParams = GlobalGlassParams(),
    val procedural: ProceduralGlassParams = ProceduralGlassParams(),
    val bottomBar: BottomBarGlassParams = BottomBarGlassParams(),
    val button: ButtonGlassParams = ButtonGlassParams(),
    val panel: PanelGlassParams = PanelGlassParams(),
    val menu: MenuGlassParams = MenuGlassParams(),
    val switch: SwitchGlassParams = SwitchGlassParams(),
    /** 按钮/面板/菜单/开关等控件的常态双层透镜层 (复刻底栏拖动跟手态透镜参数)。 */
    val controlLens: ControlLensGlassParams = ControlLensGlassParams(),
)

/** 全局：按压弹簧、着色器开关与模糊 sigma 换算比例。 */
@Serializable
data class GlobalGlassParams(
    /** 所有玻璃按钮 / 开关按压缩放目标值（默认 1.10x）。 */
    val pressScale: Float = 1.10f,
    /** 按压缩放弹簧阻尼比。 */
    val pressDamping: Float = 0.42f,
    /** 按压缩放弹簧刚度。 */
    val pressStiffness: Float = 650f,
    /** 模糊半径（dp）换算为系统 blur sigma 的比例。 */
    val blurSigmaScale: Float = 0.45f,
    /** 强制走程序化玻璃兜底（调试低版本 / 排查着色器问题用）。 */
    val forceProceduralFallback: Boolean = false,
)

/** 无 RuntimeShader 或强制兜底时的程序化玻璃参数。 */
@Serializable
data class ProceduralGlassParams(
    val darkLightenMix: Float = 0.09f,
    val lightLightenMix: Float = 0.58f,
    val topAlphaAdd: Float = 0.06f,
    val bottomAlphaSub: Float = 0.05f,
    val topHighlightAlphaDark: Float = 0.18f,
    val topHighlightAlphaLight: Float = 0.36f,
    val topHighlightSoftAlphaDark: Float = 0.05f,
    val topHighlightSoftAlphaLight: Float = 0.08f,
    val bottomShadeAlphaDark: Float = 0.20f,
    val bottomShadeAlphaLight: Float = 0.06f,
    val rimTopAlphaDark: Float = 0.46f,
    val rimTopAlphaLight: Float = 0.78f,
    val rimBottomAlphaDark: Float = 0.08f,
    val rimBottomAlphaLight: Float = 0.18f,
    val innerGlowAlphaDark: Float = 0.16f,
    val innerGlowAlphaLight: Float = 0.26f,
    val rimWidthDp: Float = 1f,
    val innerGlowWidthDp: Float = 0.6f,
    val innerGlowMinSizeDp: Float = 8f,
    val shadowAmbientAlphaDark: Float = 0.28f,
    val shadowAmbientAlphaLight: Float = 0.16f,
    val shadowSpotAlphaDark: Float = 0.36f,
    val shadowSpotAlphaLight: Float = 0.22f,
)

/** 悬浮底栏（胶囊 + 搜索圆钮 + 选中透镜 + 手势/动画）。 */
@Serializable
data class BottomBarGlassParams(
    // ---- 几何 ----
    val barRowPaddingDp: Float = 14f,
    val minHeightDp: Float = 64f,
    val innerPaddingDp: Float = 4f,
    val contentSpacingDp: Float = 12f,
    val gestureMarginDp: Float = 16f,
    val gestureThresholdDp: Float = 16f,
    val threeButtonThresholdDp: Float = 28f,
    val midMarginExtraDp: Float = 4f,
    val minTabWidthDp: Float = 64f,
    val labelExtraWidthDp: Float = 18f,
    val tabVerticalSpacingDp: Float = 1f,
    val tabLabelFontSizeSp: Float = 11f,
    val tabLabelLineHeightSp: Float = 14f,
    val searchGapDp: Float = 10f,
    val searchButtonSizeScale: Float = 1f,
    val searchIconSizeScale: Float = 1f,
    val searchLabelFontSizeSp: Float = 11f,
    val searchLabelLineHeightSp: Float = 14f,
    val searchLabelSpacingDp: Float = 1f,
    val capsuleWidthDamping: Float = 0.9f,
    val capsuleWidthStiffness: Float = 500f,

    // ---- 胶囊光学 / 表面 ----
    val blurRadiusDp: Float = 4f,
    val saturation: Float = 1.5f,
    val refractionHeightDp: Float = 24f,
    val refractionAmountDp: Float = 24f,
    val depthEffect: Boolean = false,
    val chromaticAberration: Float = 0f,
    val containerTintLightWhiteMix: Float = 0.72f,
    val containerTintDarkWhiteMix: Float = 0.08f,
    val containerTintAlpha: Float = 0.40f,
    val fallbackAccentAlpha: Float = 0.15f,

    // ---- 描边 / 阴影 / 按压高光 ----
    val rimWidthDp: Float = 1f,
    val rimTopAlphaDark: Float = 0.22f,
    val rimTopAlphaLight: Float = 0.45f,
    val rimBottomAlphaDark: Float = 0.03f,
    val rimBottomAlphaLight: Float = 0.10f,
    val shadowElevationDp: Float = 10f,
    val shadowAmbientAlpha: Float = 0.22f,
    val shadowSpotAlpha: Float = 0.32f,
    val rubberBandDp: Float = 4f,
    val pressScaleExtraDp: Float = 8f,
    val pressWhiteAlpha: Float = 0.03f,
    val pressRadialGlowAlpha: Float = 0.06f,
    val pressRadialGlowRadiusScale: Float = 1.2f,

    // ---- 选中透镜 ----
    val lensRefractionHeightDp: Float = 10f,
    val lensRefractionAmountDp: Float = 14f,
    val lensBlurRadiusDp: Float = 0f,
    val lensSaturation: Float = 1f,
    val lensDepthEffect: Boolean = true,
    val lensChromaticAberration: Float = 0.5f,
    /** 仅在按压 / 滑页时折射；关闭后空闲态也保持折射。 */
    val lensRefractOnPressOnly: Boolean = true,
    val lensPressScale: Float = 66f / 56f,
    val lensIconPressScale: Float = 1.1f,
    val lensSurfaceTintAlphaDark: Float = 0.10f,
    val lensSurfaceTintAlphaLight: Float = 0.10f,
    val lensPressedOverlayAlpha: Float = 0.03f,
    val lensInnerShadowHeightDp: Float = 8f,
    val lensInnerShadowAlpha: Float = 0.15f,
    val lensFallbackAccentAlpha: Float = 0.15f,

    // ---- 颜色覆盖（留空 = 跟随主题） ----
    val selectedColorHex: String = "",
    val unselectedColorHex: String = "",

    // ---- 手势 / 透镜弹簧 ----
    val valueSpringDamping: Float = 1f,
    val valueSpringStiffness: Float = 1000f,
    val pressSpringDamping: Float = 1f,
    val pressSpringStiffness: Float = 1000f,
    val releaseSpringDamping: Float = 1f,
    val releaseSpringStiffness: Float = 2777.8f,
    val dragReturnSpringDamping: Float = 1f,
    val dragReturnSpringStiffness: Float = 833.3f,
    val pagerTriggerFraction: Float = 1f / 3f,
    val pagerSpringDamping: Float = 1f,
    val pagerSpringStiffness: Float = 800f,
    val settlePressDistance: Float = 0.04f,
    val settlePressTimeoutMs: Int = 180,
)

/** 顶栏 / 独立玻璃按钮（liquidGlassButton）。 */
@Serializable
data class ButtonGlassParams(
    val defaultElevationDp: Float = 10f,
    val defaultAlpha: Float = 0.58f,
    val refractionHeightDp: Float = 24f,
    val refractionAmountDp: Float = 24f,
    val blurRadiusDp: Float = 4f,
    val saturation: Float = 1.5f,
    val chromaticAberration: Float = 0f,
    val depthEffect: Boolean = false,
    val surfaceTintAlpha: Float = 0.40f,
    val baseAlphaScale: Float = 0.72f,
    val baseAlphaMin: Float = 0.36f,
    val baseAlphaMax: Float = 0.72f,
    val topMixDark: Float = 0.18f,
    val topMixLight: Float = 0.42f,
    val midMixDark: Float = 0.05f,
    val midMixLight: Float = 0f,
    val bottomMixDark: Float = 0.30f,
    val bottomMixLight: Float = 0.12f,
    val shadowAmbientAlphaDark: Float = 0.28f,
    val shadowAmbientAlphaLight: Float = 0.16f,
    val shadowSpotAlphaDark: Float = 0.36f,
    val shadowSpotAlphaLight: Float = 0.22f,
    val rimWidthDp: Float = 1f,
    val rimTopAlphaDark: Float = 0.22f,
    val rimTopAlphaLight: Float = 0.45f,
    val rimBottomAlphaDark: Float = 0.03f,
    val rimBottomAlphaLight: Float = 0.10f,
    // 顶栏独立玻璃控件几何
    val iconButtonSizeDp: Float = 44f,
    val capsuleMinHeightDp: Float = 40f,
    val capsuleHorizontalPaddingDp: Float = 14f,
    val topBarHorizontalPaddingDp: Float = 14f,
    val topBarVerticalPaddingDp: Float = 6f,
)

/** 面板 / 弹窗 / 多选栏 / Toast 等通用液态玻璃。 */
@Serializable
data class PanelGlassParams(
    val cornerRadiusDp: Float = 24f,
    // 默认与主界面按钮/底栏同源: 10dp 高度 + 0.58 透明度 + 40% 表面染色 + 同款合成底图混合
    val defaultElevationDp: Float = 10f,
    val defaultAlpha: Float = 0.58f,
    val refractionHeightDp: Float = 24f,
    val refractionAmountDp: Float = 24f,
    val blurRadiusDp: Float = 4f,
    val saturation: Float = 1.5f,
    val chromaticAberration: Float = 0f,
    val depthEffect: Boolean = false,
    val surfaceTintScale: Float = 1f,
    val surfaceTintMax: Float = 0.40f,
    val baseAlphaScale: Float = 0.72f,
    val baseAlphaMin: Float = 0.36f,
    val baseAlphaMax: Float = 0.72f,
    val topMixDark: Float = 0.18f,
    val topMixLight: Float = 0.42f,
    val midMixDark: Float = 0.05f,
    val midMixLight: Float = 0f,
    val bottomMixDark: Float = 0.30f,
    val bottomMixLight: Float = 0.12f,
    val shadowAmbientAlphaDark: Float = 0.28f,
    val shadowAmbientAlphaLight: Float = 0.16f,
    val shadowSpotAlphaDark: Float = 0.36f,
    val shadowSpotAlphaLight: Float = 0.22f,
    val rimWidthDp: Float = 1f,
    val rimTopAlphaDark: Float = 0.22f,
    val rimTopAlphaLight: Float = 0.45f,
    val rimBottomAlphaDark: Float = 0.03f,
    val rimBottomAlphaLight: Float = 0.10f,
    // 弹窗 / 底部弹层覆盖值
    val dialogElevationDp: Float = 10f,
    val dialogAlpha: Float = 0.58f,
    val sheetElevationDp: Float = 10f,
    val sheetAlpha: Float = 0.58f,
)

/** 下拉菜单（透明合成底图 + 边缘折射）。 */
@Serializable
data class MenuGlassParams(
    val cornerRadiusDp: Float = 24f,
    val elevationDp: Float = 10f,
    val alpha: Float = 0.58f,
)

/** 按钮 / 面板 / 菜单 / 开关等控件的常态双层透镜层参数。 */
@Serializable
data class ControlLensGlassParams(
    /** 开启后所有液态玻璃控件走双层渲染: 底层原有玻璃 + 上层常态透镜。 */
    val enabled: Boolean = true,
    /** true = 直接复用底栏选中透镜的折射/景深/色散/模糊参数; false = 使用下方独立参数。 */
    val followBottomBarLens: Boolean = true,
    val blurRadiusDp: Float = 0f,
    val saturation: Float = 1f,
    val refractionHeightDp: Float = 10f,
    val refractionAmountDp: Float = 14f,
    val depthEffect: Boolean = true,
    val chromaticAberration: Float = 0.5f,
)

/** 开关（轨道玻璃 + 滑块玻璃透镜）。 */
@Serializable
data class SwitchGlassParams(
    val boxWidthDp: Float = 48f,
    val thumbSizeDp: Float = 26f,
    val trackWidthDp: Float = 42f,
    val trackHeightDp: Float = 26f,
    val enabledAlpha: Float = 0.45f,
    val trackFallbackCheckedAlpha: Float = 0.5f,
    val trackElevationDp: Float = 2f,
    val trackAlpha: Float = 0.70f,
    val trackRefractionHeightDp: Float = 24f,
    val trackRefractionAmountDp: Float = 24f,
    val trackBlurRadiusDp: Float = 4f,
    val trackSaturation: Float = 1.5f,
    val trackChromaticAberration: Float = 0f,
    val trackDepthEffect: Boolean = false,
    val thumbElevationDp: Float = 4f,
    val thumbAlpha: Float = 0.50f,
    val thumbRefractionHeightDp: Float = 10f,
    val thumbRefractionAmountDp: Float = 14f,
    val thumbBlurRadiusDp: Float = 2f,
    val thumbSaturation: Float = 1.5f,
    val thumbChromaticAberration: Float = 0.5f,
    val thumbDepthEffect: Boolean = true,
    val thumbSpringDamping: Float = 0.58f,
    val thumbSpringStiffness: Float = 480f,
    /** 留空 = 跟随主题 accent / bottomBackground / 白色。 */
    val checkedTrackColorHex: String = "",
    val uncheckedTrackColorHex: String = "",
    val thumbColorHex: String = "#FFFFFF",
)

/** 把可选颜色 hex 解析成 Compose Color；空或非法时使用 fallback。 */
internal fun parseGlassColor(hex: String, fallback: Color): Color {
    if (hex.isBlank()) return fallback
    return runCatching { Color(ColorUtils.parseColor(hex.trim())) }.getOrDefault(fallback)
}

/** 把 Compose Color 格式化为 #AARRGGBB，便于设置页回填。 */
internal fun colorToGlassHex(color: Color): String {
    val argb = color.toArgbCompat()
    return "#" + argb.toUInt().toString(16).uppercase().padStart(8, '0')
}

private fun Color.toArgbCompat(): Int {
    val a = ((alpha * 255f).toInt() and 0xFF) shl 24
    val r = ((red * 255f).toInt() and 0xFF) shl 16
    val g = ((green * 255f).toInt() and 0xFF) shl 8
    val b = (blue * 255f).toInt() and 0xFF
    return a or r or g or b
}

/**
 * 液态玻璃参数单例：内存中保存 Compose 可观察状态，任何字段变动即时驱动所有玻璃重绘；
 * 落盘为独立可读 JSON 文件 [fileName]。
 */
object GlassConfigStore {
    const val fileName = "liquidGlassConfig.json"

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
        isLenient = true
    }

    private var loaded = false
    private var _config by mutableStateOf(LiquidGlassConfig())
    private var _loadError by mutableStateOf<String?>(null)
    private var _lastSavedOk by mutableStateOf(true)

    /** 当前生效参数（读取即触发初始化：文件不存在时自动生成默认配置文件）。 */
    val config: LiquidGlassConfig
        get() {
            ensureLoaded()
            return _config
        }

    /** 最近一次读取配置文件是否失败（文件损坏时保留旧文件，不自动覆盖）。 */
    val loadError: String? get() = _loadError
    val lastSavedOk: Boolean get() = _lastSavedOk

    val filePath: String?
        get() = runCatching {
            AppFilesDirs.get().filesDir + BackupFileOps.separator + fileName
        }.getOrNull()

    private fun ensureLoaded() {
        if (loaded) return
        val dir = runCatching { AppFilesDirs.get().filesDir }.getOrNull() ?: return
        loaded = true
        val path = dir + BackupFileOps.separator + fileName
        runCatching {
            if (BackupFileOps.exists(path)) {
                val text = BackupFileOps.readText(path)
                val decoded = json.decodeFromString<LiquidGlassConfig>(text)
                _config = migrate(decoded).normalized()
                if (decoded.version < LiquidGlassConfig().version) {
                    runCatching { BackupFileOps.writeText(path, prettyJson(_config)) }
                }
                _loadError = null
            } else {
                _config = LiquidGlassConfig()
                BackupFileOps.writeText(path, prettyJson(_config))
                _loadError = null
            }
        }.onFailure { e ->
            _loadError = e.message ?: e::class.simpleName
        }
    }

    /** 更新内存参数；[persist] 为 false 用于滑杆拖动实时预览，松手后再统一落盘。 */
    fun update(persist: Boolean = true, transform: (LiquidGlassConfig) -> LiquidGlassConfig) {
        ensureLoaded()
        _config = transform(_config).normalized()
        if (persist) save()
    }

    /** 把当前内存参数写入配置文件。 */
    fun save() {
        ensureLoaded()
        val path = filePath ?: return
        runCatching {
            BackupFileOps.writeText(path, prettyJson(_config))
            _lastSavedOk = true
            _loadError = null
        }.onFailure { e ->
            _lastSavedOk = false
            _loadError = e.message ?: e::class.simpleName
        }
    }

    /** 恢复全部默认值并写盘。 */
    fun reset() {
        ensureLoaded()
        _config = LiquidGlassConfig()
        _loadError = null
        save()
    }

    /** 重新从磁盘载入（手动改完 JSON 后不重启 App 即可生效）。 */
    fun reload(): Boolean {
        val path = filePath ?: return false
        return runCatching {
            if (BackupFileOps.exists(path)) {
                _config = decodeConfig(BackupFileOps.readText(path))
            } else {
                _config = LiquidGlassConfig()
                BackupFileOps.writeText(path, prettyJson(_config))
            }
            _loadError = null
            true
        }.onFailure { e ->
            _loadError = e.message ?: e::class.simpleName
        }.getOrDefault(false)
    }

    /** 导出当前配置为格式化 JSON 文本。 */
    fun exportJson(): String = prettyJson(config)

    /** 导入 JSON 文本，成功后写盘并立即生效。 */
    fun importJson(text: String): Boolean = runCatching {
        val parsed = decodeConfig(text)
        _config = parsed
        _loadError = null
        save()
        _lastSavedOk
    }.onFailure { e ->
        _loadError = e.message ?: e::class.simpleName
    }.getOrDefault(false)

    private fun prettyJson(value: LiquidGlassConfig): String = json.encodeToString(value)

    private fun decodeConfig(text: String): LiquidGlassConfig =
        migrate(json.decodeFromString<LiquidGlassConfig>(text)).normalized()

    /**
     * v1 → v2: 面板/菜单默认参数对齐主界面按钮玻璃 (10dp/0.58/40% 染色/同款合成底图混色)。
     * 只替换仍停留在旧默认值的字段, 用户手动改过的字段保留原值。
     */
    private fun migrate(cfg: LiquidGlassConfig): LiquidGlassConfig {
        if (cfg.version >= 2) return cfg
        val p = cfg.panel
        val np = PanelGlassParams()
        val migratedPanel = p.copy(
            defaultElevationDp = if (p.defaultElevationDp == 14f) np.defaultElevationDp else p.defaultElevationDp,
            defaultAlpha = if (p.defaultAlpha == 0.72f) np.defaultAlpha else p.defaultAlpha,
            surfaceTintScale = if (p.surfaceTintScale == 0.35f) np.surfaceTintScale else p.surfaceTintScale,
            surfaceTintMax = if (p.surfaceTintMax == 0.34f) np.surfaceTintMax else p.surfaceTintMax,
            baseAlphaScale = if (p.baseAlphaScale == 0.92f) np.baseAlphaScale else p.baseAlphaScale,
            baseAlphaMin = if (p.baseAlphaMin == 0.42f) np.baseAlphaMin else p.baseAlphaMin,
            baseAlphaMax = if (p.baseAlphaMax == 0.92f) np.baseAlphaMax else p.baseAlphaMax,
            topMixDark = if (p.topMixDark == 0.10f) np.topMixDark else p.topMixDark,
            topMixLight = if (p.topMixLight == 0.30f) np.topMixLight else p.topMixLight,
            bottomMixDark = if (p.bottomMixDark == 0.22f) np.bottomMixDark else p.bottomMixDark,
            bottomMixLight = if (p.bottomMixLight == 0.08f) np.bottomMixLight else p.bottomMixLight,
            dialogElevationDp = if (p.dialogElevationDp == 14f) np.dialogElevationDp else p.dialogElevationDp,
            dialogAlpha = if (p.dialogAlpha == 0.68f) np.dialogAlpha else p.dialogAlpha,
            sheetElevationDp = if (p.sheetElevationDp == 16f) np.sheetElevationDp else p.sheetElevationDp,
            sheetAlpha = if (p.sheetAlpha == 0.70f) np.sheetAlpha else p.sheetAlpha,
        )
        val m = cfg.menu
        val nm = MenuGlassParams()
        val migratedMenu = m.copy(
            cornerRadiusDp = if (m.cornerRadiusDp == 20f) nm.cornerRadiusDp else m.cornerRadiusDp,
            elevationDp = if (m.elevationDp == 12f) nm.elevationDp else m.elevationDp,
            alpha = if (m.alpha == 0.55f) nm.alpha else m.alpha,
        )
        return cfg.copy(
            version = 2,
            panel = migratedPanel,
            menu = migratedMenu,
        )
    }

    private fun LiquidGlassConfig.normalized(): LiquidGlassConfig = copy(
        bottomBar = bottomBar.let { b ->
            b.copy(
                barRowPaddingDp = b.barRowPaddingDp.coerceIn(0f, 80f),
                minHeightDp = b.minHeightDp.coerceIn(32f, 140f),
                innerPaddingDp = b.innerPaddingDp.coerceIn(0f, 30f),
                contentSpacingDp = b.contentSpacingDp.coerceIn(0f, 80f),
                gestureMarginDp = b.gestureMarginDp.coerceIn(0f, 80f),
                minTabWidthDp = b.minTabWidthDp.coerceIn(28f, 160f),
                blurRadiusDp = b.blurRadiusDp.coerceIn(0f, 80f),
                saturation = b.saturation.coerceIn(0f, 4f),
                refractionHeightDp = b.refractionHeightDp.coerceIn(0f, 120f),
                refractionAmountDp = b.refractionAmountDp.coerceIn(0f, 120f),
                chromaticAberration = b.chromaticAberration.coerceIn(0f, 8f),
                containerTintAlpha = b.containerTintAlpha.coerceIn(0f, 1f),
                lensRefractionHeightDp = b.lensRefractionHeightDp.coerceIn(0f, 120f),
                lensRefractionAmountDp = b.lensRefractionAmountDp.coerceIn(0f, 120f),
                lensBlurRadiusDp = b.lensBlurRadiusDp.coerceIn(0f, 80f),
                lensSaturation = b.lensSaturation.coerceIn(0f, 4f),
                lensChromaticAberration = b.lensChromaticAberration.coerceIn(0f, 8f),
                lensPressScale = b.lensPressScale.coerceIn(1f, 2.5f),
                lensIconPressScale = b.lensIconPressScale.coerceIn(1f, 2f),
                tabLabelFontSizeSp = b.tabLabelFontSizeSp.coerceIn(6f, 24f),
                searchLabelFontSizeSp = b.searchLabelFontSizeSp.coerceIn(6f, 24f),
                valueSpringStiffness = b.valueSpringStiffness.coerceIn(10f, 20000f),
                pressSpringStiffness = b.pressSpringStiffness.coerceIn(10f, 20000f),
                releaseSpringStiffness = b.releaseSpringStiffness.coerceIn(10f, 20000f),
                dragReturnSpringStiffness = b.dragReturnSpringStiffness.coerceIn(10f, 20000f),
                pagerSpringStiffness = b.pagerSpringStiffness.coerceIn(10f, 20000f),
            )
        },
        button = button.let { b ->
            b.copy(
                defaultElevationDp = b.defaultElevationDp.coerceIn(0f, 80f),
                defaultAlpha = b.defaultAlpha.coerceIn(0f, 1f),
                blurRadiusDp = b.blurRadiusDp.coerceIn(0f, 80f),
                saturation = b.saturation.coerceIn(0f, 4f),
                refractionHeightDp = b.refractionHeightDp.coerceIn(0f, 120f),
                refractionAmountDp = b.refractionAmountDp.coerceIn(0f, 120f),
                chromaticAberration = b.chromaticAberration.coerceIn(0f, 8f),
                surfaceTintAlpha = b.surfaceTintAlpha.coerceIn(0f, 1f),
                iconButtonSizeDp = b.iconButtonSizeDp.coerceIn(24f, 96f),
                capsuleMinHeightDp = b.capsuleMinHeightDp.coerceIn(24f, 96f),
                capsuleHorizontalPaddingDp = b.capsuleHorizontalPaddingDp.coerceIn(0f, 48f),
            )
        },
        panel = panel.let { p ->
            p.copy(
                cornerRadiusDp = p.cornerRadiusDp.coerceIn(0f, 64f),
                defaultElevationDp = p.defaultElevationDp.coerceIn(0f, 80f),
                defaultAlpha = p.defaultAlpha.coerceIn(0f, 1f),
                dialogElevationDp = p.dialogElevationDp.coerceIn(0f, 80f),
                dialogAlpha = p.dialogAlpha.coerceIn(0f, 1f),
                sheetElevationDp = p.sheetElevationDp.coerceIn(0f, 80f),
                sheetAlpha = p.sheetAlpha.coerceIn(0f, 1f),
                blurRadiusDp = p.blurRadiusDp.coerceIn(0f, 80f),
                saturation = p.saturation.coerceIn(0f, 4f),
                refractionHeightDp = p.refractionHeightDp.coerceIn(0f, 120f),
                refractionAmountDp = p.refractionAmountDp.coerceIn(0f, 120f),
                chromaticAberration = p.chromaticAberration.coerceIn(0f, 8f),
            )
        },
        menu = menu.let { m ->
            m.copy(
                cornerRadiusDp = m.cornerRadiusDp.coerceIn(0f, 64f),
                elevationDp = m.elevationDp.coerceIn(0f, 80f),
                alpha = m.alpha.coerceIn(0f, 1f),
            )
        },
        switch = switch.let { s ->
            s.copy(
                boxWidthDp = s.boxWidthDp.coerceIn(24f, 120f),
                thumbSizeDp = s.thumbSizeDp.coerceIn(12f, 96f),
                trackWidthDp = s.trackWidthDp.coerceIn(16f, 120f),
                trackHeightDp = s.trackHeightDp.coerceIn(12f, 96f),
                trackBlurRadiusDp = s.trackBlurRadiusDp.coerceIn(0f, 80f),
                trackRefractionHeightDp = s.trackRefractionHeightDp.coerceIn(0f, 120f),
                trackRefractionAmountDp = s.trackRefractionAmountDp.coerceIn(0f, 120f),
                thumbBlurRadiusDp = s.thumbBlurRadiusDp.coerceIn(0f, 80f),
                thumbRefractionHeightDp = s.thumbRefractionHeightDp.coerceIn(0f, 120f),
                thumbRefractionAmountDp = s.thumbRefractionAmountDp.coerceIn(0f, 120f),
                thumbSpringStiffness = s.thumbSpringStiffness.coerceIn(10f, 20000f),
            )
        },
        global = global.let { g ->
            g.copy(
                pressScale = g.pressScale.coerceIn(1f, 2f),
                pressStiffness = g.pressStiffness.coerceIn(10f, 20000f),
                blurSigmaScale = g.blurSigmaScale.coerceIn(0.05f, 2f),
            )
        },
        controlLens = controlLens.let { l ->
            l.copy(
                blurRadiusDp = l.blurRadiusDp.coerceIn(0f, 80f),
                saturation = l.saturation.coerceIn(0f, 4f),
                refractionHeightDp = l.refractionHeightDp.coerceIn(0f, 120f),
                refractionAmountDp = l.refractionAmountDp.coerceIn(0f, 120f),
                chromaticAberration = l.chromaticAberration.coerceIn(0f, 8f),
            )
        },
    )
}
