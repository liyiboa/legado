package io.legado.app.ui.config

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.toast.Toasters
import io.legado.app.ui.compose.component.AlertButton
import io.legado.app.ui.compose.component.AppAlertDialog
import io.legado.app.ui.compose.component.AppSlider
import io.legado.app.ui.compose.component.AppSwitch
import io.legado.app.ui.compose.preference.ColorPickerDialog
import io.legado.app.ui.compose.preference.PreferenceRow
import io.legado.app.ui.compose.preference.PreferenceScreen
import io.legado.app.ui.compose.preference.PreferenceScope
import io.legado.app.ui.compose.preference.preference
import io.legado.app.ui.compose.preference.preferenceCategory
import io.legado.app.ui.compose.theme.AppTheme
import io.legado.app.ui.compose.theme.BottomBarGlassParams
import io.legado.app.ui.compose.theme.ButtonGlassParams
import io.legado.app.ui.compose.theme.ControlLensGlassParams
import io.legado.app.ui.compose.theme.GlassConfigStore
import io.legado.app.ui.compose.theme.GlobalGlassParams
import io.legado.app.ui.compose.theme.LiquidGlassSurface
import io.legado.app.ui.compose.theme.MenuGlassParams
import io.legado.app.ui.compose.theme.PanelGlassParams
import io.legado.app.ui.compose.theme.ProceduralGlassParams
import io.legado.app.ui.compose.theme.SwitchGlassParams
import io.legado.app.ui.compose.theme.colorToGlassHex
import io.legado.app.ui.compose.theme.liquidGlass
import io.legado.app.ui.compose.theme.parseGlassColor
import io.legado.app.ui.dialog.TextInputDialog
import io.legado.app.ui.root.PlatformCapabilityProviders
import io.legado.app.utils.ColorUtils
import kotlin.math.roundToInt

private fun updateBottom(persist: Boolean, transform: (BottomBarGlassParams) -> BottomBarGlassParams) {
    GlassConfigStore.update(persist) { it.copy(bottomBar = transform(it.bottomBar)) }
}

private fun updateButton(persist: Boolean, transform: (ButtonGlassParams) -> ButtonGlassParams) {
    GlassConfigStore.update(persist) { it.copy(button = transform(it.button)) }
}

private fun updatePanel(persist: Boolean, transform: (PanelGlassParams) -> PanelGlassParams) {
    GlassConfigStore.update(persist) { it.copy(panel = transform(it.panel)) }
}

private fun updateMenu(persist: Boolean, transform: (MenuGlassParams) -> MenuGlassParams) {
    GlassConfigStore.update(persist) { it.copy(menu = transform(it.menu)) }
}

private fun updateSwitch(persist: Boolean, transform: (SwitchGlassParams) -> SwitchGlassParams) {
    GlassConfigStore.update(persist) { it.copy(switch = transform(it.switch)) }
}

private fun updateGlobal(persist: Boolean, transform: (GlobalGlassParams) -> GlobalGlassParams) {
    GlassConfigStore.update(persist) { it.copy(global = transform(it.global)) }
}

private fun updateProcedural(persist: Boolean, transform: (ProceduralGlassParams) -> ProceduralGlassParams) {
    GlassConfigStore.update(persist) { it.copy(procedural = transform(it.procedural)) }
}

private fun updateControlLens(persist: Boolean, transform: (ControlLensGlassParams) -> ControlLensGlassParams) {
    GlassConfigStore.update(persist) { it.copy(controlLens = transform(it.controlLens)) }
}

private fun formatValue(value: Float, decimals: Int): String {
    val factor = when (decimals) {
        0 -> 1f
        1 -> 10f
        2 -> 100f
        else -> 1000f
    }
    val rounded = (value * factor).roundToInt() / factor
    return if (decimals == 0) rounded.toInt().toString() else rounded.toString()
}

private fun PreferenceScope.glassSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    suffix: String = "",
    decimals: Int = 2,
    onChange: (Float) -> Unit,
    onCommit: () -> Unit = { GlassConfigStore.save() },
) {
    val steps = ((range.endInclusive - range.start) / step).roundToInt().coerceAtLeast(1)
    val intValue = ((value - range.start) / step).roundToInt().coerceIn(0, steps)
    preferenceItem {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    color = AppTheme.colors.primaryText,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatValue(value, decimals) + suffix,
                    color = AppTheme.colors.accent,
                    fontSize = 13.sp,
                )
            }
            AppSlider(
                value = intValue,
                max = steps,
                min = 0,
                modifier = Modifier.fillMaxWidth(),
                onValueChange = { index ->
                    onChange(range.start + index * step)
                },
                onValueChangeFinished = { onCommit() },
            )
        }
    }
}

private fun PreferenceScope.glassSwitchRow(
    title: String,
    summary: String? = null,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    preferenceItem {
        PreferenceRow(
            title = title,
            summary = summary,
            onClick = { onChange(!checked) },
            switchState = checked,
            widget = { AppSwitch(checked = checked, onCheckedChange = null) },
        )
    }
}

private fun PreferenceScope.glassColorRow(
    title: String,
    summary: String,
    currentHex: String,
    fallback: Color,
    onPicked: (String) -> Unit,
) = preferenceItem {
    var showPicker by remember { mutableStateOf(false) }
    val parsed = parseGlassColor(currentHex, fallback)
    val display = if (currentHex.isBlank()) {
        "$summary（跟随主题 ${colorToGlassHex(parsed)}）"
    } else {
        "$summary $currentHex"
    }
    PreferenceRow(
        title = title,
        summary = display,
        onClick = { showPicker = true },
        widget = {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(parsed)
                    .border(1.dp, AppTheme.colors.secondaryText, CircleShape),
            )
        },
    )
    if (showPicker) {
        val initColor = ColorUtils.parseColor(colorToGlassHex(parsed))
        ColorPickerDialog(
            initColor = initColor,
            title = title,
            showAlphaSlider = false,
            onDismissRequest = { showPicker = false },
            onConfirm = { picked ->
                showPicker = false
                val hex = "#" + picked.toUInt().toString(16).uppercase().padStart(8, '0')
                onPicked(hex)
                GlassConfigStore.save()
            },
        )
    }
}

/**
 * 液态玻璃参数可视化设置页：所有参数改动即时写入内存并驱动全局重绘，
 * 滑杆松手 / 开关切换时落盘到独立配置文件 [GlassConfigStore.fileName]。
 */
@Composable
fun LiquidGlassConfigScreen() {
    val cfg = GlassConfigStore.config
    val colors = AppTheme.colors
    var showExport by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }

    AppTheme {
        PreferenceScreen {
            preferenceCategory("预览与配置文件")
            preferenceItem {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    GlassPreviewCard()
                }
            }
            preference(
                title = "配置文件：${GlassConfigStore.fileName}",
                summary = "应用 files 目录下独立 JSON 文件；可直接编辑后点下方重新加载",
            )
            preference(
                title = "重新加载配置文件",
                summary = "手动修改 JSON 后无需重启 App 即生效",
                onClick = {
                    if (GlassConfigStore.reload()) {
                        Toasters.get().toast("已重新加载液态玻璃配置")
                    } else {
                        Toasters.get().toast("加载失败：${GlassConfigStore.loadError ?: "未知错误"}")
                    }
                },
            )
            preference(
                title = "导出 / 复制 JSON",
                summary = "查看当前完整参数并一键复制",
                onClick = { showExport = true },
            )
            preference(
                title = "导入 JSON",
                summary = "粘贴配置文本后立即生效并写盘",
                onClick = { showImport = true },
            )
            preference(
                title = "恢复默认参数",
                summary = "恢复 3.26.12215 默认液态玻璃观感并重写配置文件",
                onClick = { showReset = true },
            )

            preferenceCategory("全局与兜底")
            glassSlider(
                title = "按钮按压放大比例",
                value = cfg.global.pressScale,
                range = 1f..1.5f,
                step = 0.01f,
                suffix = "x",
                onChange = { v -> updateGlobal(false) { it.copy(pressScale = v) } },
            )
            glassSlider(
                title = "按压弹簧阻尼",
                value = cfg.global.pressDamping,
                range = 0.15f..1f,
                step = 0.01f,
                onChange = { v -> updateGlobal(false) { it.copy(pressDamping = v) } },
            )
            glassSlider(
                title = "按压弹簧刚度",
                value = cfg.global.pressStiffness,
                range = 100f..2000f,
                step = 10f,
                decimals = 0,
                onChange = { v -> updateGlobal(false) { it.copy(pressStiffness = v) } },
            )
            glassSlider(
                title = "模糊半径 → sigma 比例",
                value = cfg.global.blurSigmaScale,
                range = 0.1f..1f,
                step = 0.01f,
                onChange = { v -> updateGlobal(false) { it.copy(blurSigmaScale = v) } },
            )
            glassSwitchRow(
                title = "强制程序化玻璃兜底",
                summary = "关闭 AGSL/SkSL 着色器，用于调试低版本兜底效果",
                checked = cfg.global.forceProceduralFallback,
                onChange = { v ->
                    updateGlobal(true) { it.copy(forceProceduralFallback = v) }
                },
            )

            preferenceCategory("控件常态双层透镜")
            glassSwitchRow(
                title = "启用控件双层渲染",
                summary = "按钮、顶栏、面板、弹窗、菜单、开关在常态下: 底层玻璃 + 上层透镜",
                checked = cfg.controlLens.enabled,
                onChange = { v -> updateControlLens(true) { it.copy(enabled = v) } },
            )
            glassSwitchRow(
                title = "跟随底栏选中透镜参数",
                summary = "开启后上层透镜直接复用底栏选中透镜的折射/景深/色散参数",
                checked = cfg.controlLens.followBottomBarLens,
                onChange = { v -> updateControlLens(true) { it.copy(followBottomBarLens = v) } },
            )
            glassSlider(
                title = "控件透镜模糊半径",
                value = cfg.controlLens.blurRadiusDp,
                range = 0f..16f,
                step = 0.5f,
                suffix = "dp",
                decimals = 1,
                onChange = { v -> updateControlLens(false) { it.copy(blurRadiusDp = v) } },
            )
            glassSlider(
                title = "控件透镜饱和度",
                value = cfg.controlLens.saturation,
                range = 0f..3f,
                step = 0.05f,
                onChange = { v -> updateControlLens(false) { it.copy(saturation = v) } },
            )
            glassSlider(
                title = "控件透镜折射高度",
                value = cfg.controlLens.refractionHeightDp,
                range = 0f..64f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateControlLens(false) { it.copy(refractionHeightDp = v) } },
            )
            glassSlider(
                title = "控件透镜折射强度",
                value = cfg.controlLens.refractionAmountDp,
                range = 0f..64f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateControlLens(false) { it.copy(refractionAmountDp = v) } },
            )
            glassSwitchRow(
                title = "控件透镜景深增强",
                checked = cfg.controlLens.depthEffect,
                onChange = { v -> updateControlLens(true) { it.copy(depthEffect = v) } },
            )
            glassSlider(
                title = "控件透镜色散",
                value = cfg.controlLens.chromaticAberration,
                range = 0f..3f,
                step = 0.05f,
                onChange = { v -> updateControlLens(false) { it.copy(chromaticAberration = v) } },
            )

            preferenceCategory("底栏 · 几何")
            glassSlider(
                title = "底栏最小高度",
                value = cfg.bottomBar.minHeightDp,
                range = 44f..100f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(minHeightDp = v) } },
            )
            glassSlider(
                title = "胶囊内边距",
                value = cfg.bottomBar.innerPaddingDp,
                range = 0f..16f,
                step = 0.5f,
                suffix = "dp",
                decimals = 1,
                onChange = { v -> updateBottom(false) { it.copy(innerPaddingDp = v) } },
            )
            glassSlider(
                title = "底栏左右行边距",
                value = cfg.bottomBar.barRowPaddingDp,
                range = 0f..48f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(barRowPaddingDp = v) } },
            )
            glassSlider(
                title = "内容底部呼吸间距",
                value = cfg.bottomBar.contentSpacingDp,
                range = 0f..40f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(contentSpacingDp = v) } },
            )
            glassSlider(
                title = "手势条底部留白",
                value = cfg.bottomBar.gestureMarginDp,
                range = 0f..48f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(gestureMarginDp = v) } },
            )
            glassSlider(
                title = "最小 tab 宽度",
                value = cfg.bottomBar.minTabWidthDp,
                range = 44f..120f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(minTabWidthDp = v) } },
            )
            glassSlider(
                title = "标签额外宽度",
                value = cfg.bottomBar.labelExtraWidthDp,
                range = 0f..48f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(labelExtraWidthDp = v) } },
            )
            glassSlider(
                title = "tab 图标 / 文字间距",
                value = cfg.bottomBar.tabVerticalSpacingDp,
                range = 0f..8f,
                step = 0.5f,
                suffix = "dp",
                decimals = 1,
                onChange = { v -> updateBottom(false) { it.copy(tabVerticalSpacingDp = v) } },
            )
            glassSlider(
                title = "底栏标签字号",
                value = cfg.bottomBar.tabLabelFontSizeSp,
                range = 8f..20f,
                step = 0.5f,
                suffix = "sp",
                decimals = 1,
                onChange = { v -> updateBottom(false) { it.copy(tabLabelFontSizeSp = v) } },
            )
            glassSlider(
                title = "底栏标签行高",
                value = cfg.bottomBar.tabLabelLineHeightSp,
                range = 8f..24f,
                step = 0.5f,
                suffix = "sp",
                decimals = 1,
                onChange = { v -> updateBottom(false) { it.copy(tabLabelLineHeightSp = v) } },
            )
            glassSlider(
                title = "搜索圆钮与底栏间距",
                value = cfg.bottomBar.searchGapDp,
                range = 0f..32f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(searchGapDp = v) } },
            )
            glassSlider(
                title = "搜索圆钮尺寸倍率",
                value = cfg.bottomBar.searchButtonSizeScale,
                range = 0.6f..1.4f,
                step = 0.01f,
                suffix = "x",
                onChange = { v -> updateBottom(false) { it.copy(searchButtonSizeScale = v) } },
            )
            glassSlider(
                title = "搜索图标尺寸倍率",
                value = cfg.bottomBar.searchIconSizeScale,
                range = 0.6f..1.4f,
                step = 0.01f,
                suffix = "x",
                onChange = { v -> updateBottom(false) { it.copy(searchIconSizeScale = v) } },
            )
            glassSlider(
                title = "搜索文字字号",
                value = cfg.bottomBar.searchLabelFontSizeSp,
                range = 8f..20f,
                step = 0.5f,
                suffix = "sp",
                decimals = 1,
                onChange = { v -> updateBottom(false) { it.copy(searchLabelFontSizeSp = v) } },
            )
            glassSlider(
                title = "搜索文字行高",
                value = cfg.bottomBar.searchLabelLineHeightSp,
                range = 8f..24f,
                step = 0.5f,
                suffix = "sp",
                decimals = 1,
                onChange = { v -> updateBottom(false) { it.copy(searchLabelLineHeightSp = v) } },
            )
            glassSlider(
                title = "搜索图标 / 文字间距",
                value = cfg.bottomBar.searchLabelSpacingDp,
                range = 0f..8f,
                step = 0.5f,
                suffix = "dp",
                decimals = 1,
                onChange = { v -> updateBottom(false) { it.copy(searchLabelSpacingDp = v) } },
            )

            preferenceCategory("底栏 · 胶囊光学")
            glassSlider(
                title = "模糊半径",
                value = cfg.bottomBar.blurRadiusDp,
                range = 0f..20f,
                step = 0.5f,
                suffix = "dp",
                decimals = 1,
                onChange = { v -> updateBottom(false) { it.copy(blurRadiusDp = v) } },
            )
            glassSlider(
                title = "饱和度",
                value = cfg.bottomBar.saturation,
                range = 0f..3f,
                step = 0.05f,
                onChange = { v -> updateBottom(false) { it.copy(saturation = v) } },
            )
            glassSlider(
                title = "折射高度",
                value = cfg.bottomBar.refractionHeightDp,
                range = 0f..64f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(refractionHeightDp = v) } },
            )
            glassSlider(
                title = "折射强度",
                value = cfg.bottomBar.refractionAmountDp,
                range = 0f..64f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(refractionAmountDp = v) } },
            )
            glassSlider(
                title = "色散强度",
                value = cfg.bottomBar.chromaticAberration,
                range = 0f..3f,
                step = 0.05f,
                onChange = { v -> updateBottom(false) { it.copy(chromaticAberration = v) } },
            )
            glassSwitchRow(
                title = "胶囊景深增强",
                summary = "折射方向叠加径向景深偏移",
                checked = cfg.bottomBar.depthEffect,
                onChange = { v -> updateBottom(true) { it.copy(depthEffect = v) } },
            )
            glassSlider(
                title = "浅色容器白色混合",
                value = cfg.bottomBar.containerTintLightWhiteMix,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateBottom(false) { it.copy(containerTintLightWhiteMix = v) } },
            )
            glassSlider(
                title = "深色容器白色混合",
                value = cfg.bottomBar.containerTintDarkWhiteMix,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateBottom(false) { it.copy(containerTintDarkWhiteMix = v) } },
            )
            glassSlider(
                title = "容器表面染色透明度",
                value = cfg.bottomBar.containerTintAlpha,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateBottom(false) { it.copy(containerTintAlpha = v) } },
            )
            glassSlider(
                title = "无 shader 兜底强调色透明度",
                value = cfg.bottomBar.fallbackAccentAlpha,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateBottom(false) { it.copy(fallbackAccentAlpha = v) } },
            )

            preferenceCategory("底栏 · 描边 / 阴影 / 按压")
            glassSlider(
                title = "描边宽度",
                value = cfg.bottomBar.rimWidthDp,
                range = 0f..4f,
                step = 0.25f,
                suffix = "dp",
                decimals = 2,
                onChange = { v -> updateBottom(false) { it.copy(rimWidthDp = v) } },
            )
            glassSlider(
                title = "浅色描边顶部透明度",
                value = cfg.bottomBar.rimTopAlphaLight,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateBottom(false) { it.copy(rimTopAlphaLight = v) } },
            )
            glassSlider(
                title = "浅色描边底部透明度",
                value = cfg.bottomBar.rimBottomAlphaLight,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateBottom(false) { it.copy(rimBottomAlphaLight = v) } },
            )
            glassSlider(
                title = "深色描边顶部透明度",
                value = cfg.bottomBar.rimTopAlphaDark,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateBottom(false) { it.copy(rimTopAlphaDark = v) } },
            )
            glassSlider(
                title = "深色描边底部透明度",
                value = cfg.bottomBar.rimBottomAlphaDark,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateBottom(false) { it.copy(rimBottomAlphaDark = v) } },
            )
            glassSlider(
                title = "外缘阴影高度",
                value = cfg.bottomBar.shadowElevationDp,
                range = 0f..30f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(shadowElevationDp = v) } },
            )
            glassSlider(
                title = "阴影环境光透明度",
                value = cfg.bottomBar.shadowAmbientAlpha,
                range = 0f..0.6f,
                step = 0.01f,
                onChange = { v -> updateBottom(false) { it.copy(shadowAmbientAlpha = v) } },
            )
            glassSlider(
                title = "阴影聚光透明度",
                value = cfg.bottomBar.shadowSpotAlpha,
                range = 0f..0.6f,
                step = 0.01f,
                onChange = { v -> updateBottom(false) { it.copy(shadowSpotAlpha = v) } },
            )
            glassSlider(
                title = "拖动橡皮筋位移",
                value = cfg.bottomBar.rubberBandDp,
                range = 0f..16f,
                step = 0.5f,
                suffix = "dp",
                decimals = 1,
                onChange = { v -> updateBottom(false) { it.copy(rubberBandDp = v) } },
            )
            glassSlider(
                title = "按压缩放额外宽度",
                value = cfg.bottomBar.pressScaleExtraDp,
                range = 0f..24f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(pressScaleExtraDp = v) } },
            )
            glassSlider(
                title = "按压白色高光",
                value = cfg.bottomBar.pressWhiteAlpha,
                range = 0f..0.15f,
                step = 0.005f,
                decimals = 3,
                onChange = { v -> updateBottom(false) { it.copy(pressWhiteAlpha = v) } },
            )
            glassSlider(
                title = "按压径向高光",
                value = cfg.bottomBar.pressRadialGlowAlpha,
                range = 0f..0.15f,
                step = 0.005f,
                decimals = 3,
                onChange = { v -> updateBottom(false) { it.copy(pressRadialGlowAlpha = v) } },
            )
            glassSlider(
                title = "径向高光半径倍率",
                value = cfg.bottomBar.pressRadialGlowRadiusScale,
                range = 0.5f..3f,
                step = 0.05f,
                suffix = "x",
                onChange = { v -> updateBottom(false) { it.copy(pressRadialGlowRadiusScale = v) } },
            )

            preferenceCategory("底栏 · 选中透镜")
            glassSlider(
                title = "透镜折射高度",
                value = cfg.bottomBar.lensRefractionHeightDp,
                range = 0f..64f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(lensRefractionHeightDp = v) } },
            )
            glassSlider(
                title = "透镜折射强度",
                value = cfg.bottomBar.lensRefractionAmountDp,
                range = 0f..64f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(lensRefractionAmountDp = v) } },
            )
            glassSlider(
                title = "透镜模糊半径",
                value = cfg.bottomBar.lensBlurRadiusDp,
                range = 0f..16f,
                step = 0.5f,
                suffix = "dp",
                decimals = 1,
                onChange = { v -> updateBottom(false) { it.copy(lensBlurRadiusDp = v) } },
            )
            glassSlider(
                title = "透镜饱和度",
                value = cfg.bottomBar.lensSaturation,
                range = 0f..3f,
                step = 0.05f,
                onChange = { v -> updateBottom(false) { it.copy(lensSaturation = v) } },
            )
            glassSlider(
                title = "透镜色散",
                value = cfg.bottomBar.lensChromaticAberration,
                range = 0f..3f,
                step = 0.05f,
                onChange = { v -> updateBottom(false) { it.copy(lensChromaticAberration = v) } },
            )
            glassSwitchRow(
                title = "透镜景深增强",
                checked = cfg.bottomBar.lensDepthEffect,
                onChange = { v -> updateBottom(true) { it.copy(lensDepthEffect = v) } },
            )
            glassSwitchRow(
                title = "仅按压 / 滑页时折射",
                summary = "关闭后空闲态选中透镜也持续折射",
                checked = cfg.bottomBar.lensRefractOnPressOnly,
                onChange = { v -> updateBottom(true) { it.copy(lensRefractOnPressOnly = v) } },
            )
            glassSlider(
                title = "按压透镜放大倍率",
                value = cfg.bottomBar.lensPressScale,
                range = 1f..1.8f,
                step = 0.01f,
                suffix = "x",
                onChange = { v -> updateBottom(false) { it.copy(lensPressScale = v) } },
            )
            glassSlider(
                title = "透镜内图标放大倍率",
                value = cfg.bottomBar.lensIconPressScale,
                range = 1f..1.5f,
                step = 0.01f,
                suffix = "x",
                onChange = { v -> updateBottom(false) { it.copy(lensIconPressScale = v) } },
            )
            glassSlider(
                title = "浅色透镜表面染色",
                value = cfg.bottomBar.lensSurfaceTintAlphaLight,
                range = 0f..0.5f,
                step = 0.005f,
                decimals = 3,
                onChange = { v -> updateBottom(false) { it.copy(lensSurfaceTintAlphaLight = v) } },
            )
            glassSlider(
                title = "深色透镜表面染色",
                value = cfg.bottomBar.lensSurfaceTintAlphaDark,
                range = 0f..0.5f,
                step = 0.005f,
                decimals = 3,
                onChange = { v -> updateBottom(false) { it.copy(lensSurfaceTintAlphaDark = v) } },
            )
            glassSlider(
                title = "透镜按压暗化遮罩",
                value = cfg.bottomBar.lensPressedOverlayAlpha,
                range = 0f..0.2f,
                step = 0.005f,
                decimals = 3,
                onChange = { v -> updateBottom(false) { it.copy(lensPressedOverlayAlpha = v) } },
            )
            glassSlider(
                title = "透镜内阴影高度",
                value = cfg.bottomBar.lensInnerShadowHeightDp,
                range = 0f..24f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(lensInnerShadowHeightDp = v) } },
            )
            glassSlider(
                title = "透镜内阴影透明度",
                value = cfg.bottomBar.lensInnerShadowAlpha,
                range = 0f..0.5f,
                step = 0.005f,
                decimals = 3,
                onChange = { v -> updateBottom(false) { it.copy(lensInnerShadowAlpha = v) } },
            )

            preferenceCategory("底栏 · 颜色覆盖")
            glassColorRow(
                title = "选中项强调色",
                summary = "选中 tab / 透镜图标颜色",
                currentHex = cfg.bottomBar.selectedColorHex,
                fallback = colors.accent,
                onPicked = { hex -> updateBottom(true) { it.copy(selectedColorHex = hex) } },
            )
            glassColorRow(
                title = "未选中项颜色",
                summary = "未选 tab 与搜索按钮图标文字颜色",
                currentHex = cfg.bottomBar.unselectedColorHex,
                fallback = colors.secondaryText,
                onPicked = { hex -> updateBottom(true) { it.copy(unselectedColorHex = hex) } },
            )
            preference(
                title = "清除底栏颜色覆盖",
                summary = "恢复跟随主题色",
                onClick = {
                    updateBottom(true) { it.copy(selectedColorHex = "", unselectedColorHex = "") }
                    Toasters.get().toast("已恢复跟随主题")
                },
            )

            preferenceCategory("底栏 · 动画 / 弹簧")
            glassSlider(
                title = "胶囊宽度弹簧阻尼",
                value = cfg.bottomBar.capsuleWidthDamping,
                range = 0.2f..1.5f,
                step = 0.05f,
                onChange = { v -> updateBottom(false) { it.copy(capsuleWidthDamping = v) } },
            )
            glassSlider(
                title = "胶囊宽度弹簧刚度",
                value = cfg.bottomBar.capsuleWidthStiffness,
                range = 50f..2000f,
                step = 10f,
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(capsuleWidthStiffness = v) } },
            )
            glassSlider(
                title = "透镜跟手弹簧阻尼",
                value = cfg.bottomBar.valueSpringDamping,
                range = 0.2f..1.5f,
                step = 0.05f,
                onChange = { v -> updateBottom(false) { it.copy(valueSpringDamping = v) } },
            )
            glassSlider(
                title = "透镜跟手弹簧刚度",
                value = cfg.bottomBar.valueSpringStiffness,
                range = 100f..5000f,
                step = 10f,
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(valueSpringStiffness = v) } },
            )
            glassSlider(
                title = "按压态弹簧阻尼",
                value = cfg.bottomBar.pressSpringDamping,
                range = 0.2f..1.5f,
                step = 0.05f,
                onChange = { v -> updateBottom(false) { it.copy(pressSpringDamping = v) } },
            )
            glassSlider(
                title = "按压态弹簧刚度",
                value = cfg.bottomBar.pressSpringStiffness,
                range = 100f..5000f,
                step = 10f,
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(pressSpringStiffness = v) } },
            )
            glassSlider(
                title = "松手回弹弹簧阻尼",
                value = cfg.bottomBar.releaseSpringDamping,
                range = 0.2f..1.5f,
                step = 0.05f,
                onChange = { v -> updateBottom(false) { it.copy(releaseSpringDamping = v) } },
            )
            glassSlider(
                title = "松手回弹弹簧刚度",
                value = cfg.bottomBar.releaseSpringStiffness,
                range = 300f..6000f,
                step = 10f,
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(releaseSpringStiffness = v) } },
            )
            glassSlider(
                title = "橡皮筋回弹弹簧阻尼",
                value = cfg.bottomBar.dragReturnSpringDamping,
                range = 0.2f..1.5f,
                step = 0.05f,
                onChange = { v -> updateBottom(false) { it.copy(dragReturnSpringDamping = v) } },
            )
            glassSlider(
                title = "橡皮筋回弹弹簧刚度",
                value = cfg.bottomBar.dragReturnSpringStiffness,
                range = 100f..4000f,
                step = 10f,
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(dragReturnSpringStiffness = v) } },
            )
            glassSlider(
                title = "滑页触发透镜阈值",
                value = cfg.bottomBar.pagerTriggerFraction,
                range = 0.1f..0.9f,
                step = 0.05f,
                onChange = { v -> updateBottom(false) { it.copy(pagerTriggerFraction = v) } },
            )
            glassSlider(
                title = "滑页透镜弹簧阻尼",
                value = cfg.bottomBar.pagerSpringDamping,
                range = 0.2f..1.5f,
                step = 0.05f,
                onChange = { v -> updateBottom(false) { it.copy(pagerSpringDamping = v) } },
            )
            glassSlider(
                title = "滑页透镜弹簧刚度",
                value = cfg.bottomBar.pagerSpringStiffness,
                range = 100f..5000f,
                step = 10f,
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(pagerSpringStiffness = v) } },
            )
            glassSlider(
                title = "松手收按压距离阈值",
                value = cfg.bottomBar.settlePressDistance,
                range = 0.01f..0.2f,
                step = 0.005f,
                decimals = 3,
                onChange = { v -> updateBottom(false) { it.copy(settlePressDistance = v) } },
            )
            glassSlider(
                title = "松手收按压超时",
                value = cfg.bottomBar.settlePressTimeoutMs.toFloat(),
                range = 0f..1000f,
                step = 10f,
                suffix = "ms",
                decimals = 0,
                onChange = { v -> updateBottom(false) { it.copy(settlePressTimeoutMs = v.roundToInt()) } },
            )

            preferenceCategory("按钮 / 顶栏玻璃")
            glassSlider(
                title = "按钮默认阴影高度",
                value = cfg.button.defaultElevationDp,
                range = 0f..30f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateButton(false) { it.copy(defaultElevationDp = v) } },
            )
            glassSlider(
                title = "按钮默认透明度",
                value = cfg.button.defaultAlpha,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateButton(false) { it.copy(defaultAlpha = v) } },
            )
            glassSlider(
                title = "按钮折射高度",
                value = cfg.button.refractionHeightDp,
                range = 0f..64f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateButton(false) { it.copy(refractionHeightDp = v) } },
            )
            glassSlider(
                title = "按钮折射强度",
                value = cfg.button.refractionAmountDp,
                range = 0f..64f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateButton(false) { it.copy(refractionAmountDp = v) } },
            )
            glassSlider(
                title = "按钮模糊半径",
                value = cfg.button.blurRadiusDp,
                range = 0f..20f,
                step = 0.5f,
                suffix = "dp",
                decimals = 1,
                onChange = { v -> updateButton(false) { it.copy(blurRadiusDp = v) } },
            )
            glassSlider(
                title = "按钮饱和度",
                value = cfg.button.saturation,
                range = 0f..3f,
                step = 0.05f,
                onChange = { v -> updateButton(false) { it.copy(saturation = v) } },
            )
            glassSlider(
                title = "按钮色散",
                value = cfg.button.chromaticAberration,
                range = 0f..3f,
                step = 0.05f,
                onChange = { v -> updateButton(false) { it.copy(chromaticAberration = v) } },
            )
            glassSwitchRow(
                title = "按钮景深增强",
                checked = cfg.button.depthEffect,
                onChange = { v -> updateButton(true) { it.copy(depthEffect = v) } },
            )
            glassSlider(
                title = "按钮表面染色透明度",
                value = cfg.button.surfaceTintAlpha,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateButton(false) { it.copy(surfaceTintAlpha = v) } },
            )
            glassSlider(
                title = "合成底图透明度倍率",
                value = cfg.button.baseAlphaScale,
                range = 0.2f..1.5f,
                step = 0.01f,
                onChange = { v -> updateButton(false) { it.copy(baseAlphaScale = v) } },
            )
            glassSlider(
                title = "合成底图最小透明度",
                value = cfg.button.baseAlphaMin,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateButton(false) { it.copy(baseAlphaMin = v) } },
            )
            glassSlider(
                title = "合成底图最大透明度",
                value = cfg.button.baseAlphaMax,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateButton(false) { it.copy(baseAlphaMax = v) } },
            )
            glassSlider(
                title = "浅色顶部提亮混合",
                value = cfg.button.topMixLight,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateButton(false) { it.copy(topMixLight = v) } },
            )
            glassSlider(
                title = "深色顶部提亮混合",
                value = cfg.button.topMixDark,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateButton(false) { it.copy(topMixDark = v) } },
            )
            glassSlider(
                title = "浅色底部压暗混合",
                value = cfg.button.bottomMixLight,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateButton(false) { it.copy(bottomMixLight = v) } },
            )
            glassSlider(
                title = "深色底部压暗混合",
                value = cfg.button.bottomMixDark,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateButton(false) { it.copy(bottomMixDark = v) } },
            )
            glassSlider(
                title = "按钮描边宽度",
                value = cfg.button.rimWidthDp,
                range = 0f..4f,
                step = 0.25f,
                suffix = "dp",
                decimals = 2,
                onChange = { v -> updateButton(false) { it.copy(rimWidthDp = v) } },
            )
            glassSlider(
                title = "浅色按钮描边顶部",
                value = cfg.button.rimTopAlphaLight,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateButton(false) { it.copy(rimTopAlphaLight = v) } },
            )
            glassSlider(
                title = "浅色按钮描边底部",
                value = cfg.button.rimBottomAlphaLight,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateButton(false) { it.copy(rimBottomAlphaLight = v) } },
            )
            glassSlider(
                title = "深色按钮描边顶部",
                value = cfg.button.rimTopAlphaDark,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateButton(false) { it.copy(rimTopAlphaDark = v) } },
            )
            glassSlider(
                title = "深色按钮描边底部",
                value = cfg.button.rimBottomAlphaDark,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateButton(false) { it.copy(rimBottomAlphaDark = v) } },
            )
            glassSlider(
                title = "顶栏图标按钮尺寸",
                value = cfg.button.iconButtonSizeDp,
                range = 32f..64f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateButton(false) { it.copy(iconButtonSizeDp = v) } },
            )
            glassSlider(
                title = "顶栏胶囊最小高度",
                value = cfg.button.capsuleMinHeightDp,
                range = 28f..64f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateButton(false) { it.copy(capsuleMinHeightDp = v) } },
            )
            glassSlider(
                title = "顶栏胶囊水平内边距",
                value = cfg.button.capsuleHorizontalPaddingDp,
                range = 0f..32f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateButton(false) { it.copy(capsuleHorizontalPaddingDp = v) } },
            )
            glassSlider(
                title = "顶栏水平边距",
                value = cfg.button.topBarHorizontalPaddingDp,
                range = 0f..32f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateButton(false) { it.copy(topBarHorizontalPaddingDp = v) } },
            )
            glassSlider(
                title = "顶栏垂直边距",
                value = cfg.button.topBarVerticalPaddingDp,
                range = 0f..24f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateButton(false) { it.copy(topBarVerticalPaddingDp = v) } },
            )

            preferenceCategory("面板 / 弹窗 / 菜单")
            glassSlider(
                title = "面板默认圆角",
                value = cfg.panel.cornerRadiusDp,
                range = 0f..48f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updatePanel(false) { it.copy(cornerRadiusDp = v) } },
            )
            glassSlider(
                title = "面板默认阴影高度",
                value = cfg.panel.defaultElevationDp,
                range = 0f..30f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updatePanel(false) { it.copy(defaultElevationDp = v) } },
            )
            glassSlider(
                title = "面板默认透明度",
                value = cfg.panel.defaultAlpha,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updatePanel(false) { it.copy(defaultAlpha = v) } },
            )
            glassSlider(
                title = "面板折射高度",
                value = cfg.panel.refractionHeightDp,
                range = 0f..64f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updatePanel(false) { it.copy(refractionHeightDp = v) } },
            )
            glassSlider(
                title = "面板折射强度",
                value = cfg.panel.refractionAmountDp,
                range = 0f..64f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updatePanel(false) { it.copy(refractionAmountDp = v) } },
            )
            glassSlider(
                title = "面板模糊半径",
                value = cfg.panel.blurRadiusDp,
                range = 0f..20f,
                step = 0.5f,
                suffix = "dp",
                decimals = 1,
                onChange = { v -> updatePanel(false) { it.copy(blurRadiusDp = v) } },
            )
            glassSlider(
                title = "面板饱和度",
                value = cfg.panel.saturation,
                range = 0f..3f,
                step = 0.05f,
                onChange = { v -> updatePanel(false) { it.copy(saturation = v) } },
            )
            glassSlider(
                title = "面板色散",
                value = cfg.panel.chromaticAberration,
                range = 0f..3f,
                step = 0.05f,
                onChange = { v -> updatePanel(false) { it.copy(chromaticAberration = v) } },
            )
            glassSwitchRow(
                title = "面板景深增强",
                checked = cfg.panel.depthEffect,
                onChange = { v -> updatePanel(true) { it.copy(depthEffect = v) } },
            )
            glassSlider(
                title = "面板表面染色系数",
                value = cfg.panel.surfaceTintScale,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updatePanel(false) { it.copy(surfaceTintScale = v) } },
            )
            glassSlider(
                title = "面板表面染色上限",
                value = cfg.panel.surfaceTintMax,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updatePanel(false) { it.copy(surfaceTintMax = v) } },
            )
            glassSlider(
                title = "面板底图透明度倍率",
                value = cfg.panel.baseAlphaScale,
                range = 0.2f..1.5f,
                step = 0.01f,
                onChange = { v -> updatePanel(false) { it.copy(baseAlphaScale = v) } },
            )
            glassSlider(
                title = "面板底图最小透明度",
                value = cfg.panel.baseAlphaMin,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updatePanel(false) { it.copy(baseAlphaMin = v) } },
            )
            glassSlider(
                title = "面板底图最大透明度",
                value = cfg.panel.baseAlphaMax,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updatePanel(false) { it.copy(baseAlphaMax = v) } },
            )
            glassSlider(
                title = "面板浅色顶部提亮",
                value = cfg.panel.topMixLight,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updatePanel(false) { it.copy(topMixLight = v) } },
            )
            glassSlider(
                title = "面板深色顶部提亮",
                value = cfg.panel.topMixDark,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updatePanel(false) { it.copy(topMixDark = v) } },
            )
            glassSlider(
                title = "面板浅色底部压暗",
                value = cfg.panel.bottomMixLight,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updatePanel(false) { it.copy(bottomMixLight = v) } },
            )
            glassSlider(
                title = "面板深色底部压暗",
                value = cfg.panel.bottomMixDark,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updatePanel(false) { it.copy(bottomMixDark = v) } },
            )
            glassSlider(
                title = "面板描边宽度",
                value = cfg.panel.rimWidthDp,
                range = 0f..4f,
                step = 0.25f,
                suffix = "dp",
                decimals = 2,
                onChange = { v -> updatePanel(false) { it.copy(rimWidthDp = v) } },
            )
            glassSlider(
                title = "面板浅色描边顶部",
                value = cfg.panel.rimTopAlphaLight,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updatePanel(false) { it.copy(rimTopAlphaLight = v) } },
            )
            glassSlider(
                title = "面板浅色描边底部",
                value = cfg.panel.rimBottomAlphaLight,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updatePanel(false) { it.copy(rimBottomAlphaLight = v) } },
            )
            glassSlider(
                title = "弹窗默认阴影高度",
                value = cfg.panel.dialogElevationDp,
                range = 0f..30f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updatePanel(false) { it.copy(dialogElevationDp = v) } },
            )
            glassSlider(
                title = "弹窗默认透明度",
                value = cfg.panel.dialogAlpha,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updatePanel(false) { it.copy(dialogAlpha = v) } },
            )
            glassSlider(
                title = "底部弹层阴影高度",
                value = cfg.panel.sheetElevationDp,
                range = 0f..30f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updatePanel(false) { it.copy(sheetElevationDp = v) } },
            )
            glassSlider(
                title = "底部弹层透明度",
                value = cfg.panel.sheetAlpha,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updatePanel(false) { it.copy(sheetAlpha = v) } },
            )
            glassSlider(
                title = "菜单圆角",
                value = cfg.menu.cornerRadiusDp,
                range = 0f..40f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateMenu(false) { it.copy(cornerRadiusDp = v) } },
            )
            glassSlider(
                title = "菜单阴影高度",
                value = cfg.menu.elevationDp,
                range = 0f..30f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateMenu(false) { it.copy(elevationDp = v) } },
            )
            glassSlider(
                title = "菜单透明度",
                value = cfg.menu.alpha,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateMenu(false) { it.copy(alpha = v) } },
            )

            preferenceCategory("开关玻璃")
            glassSlider(
                title = "开关视觉宽度",
                value = cfg.switch.boxWidthDp,
                range = 36f..80f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateSwitch(false) { it.copy(boxWidthDp = v) } },
            )
            glassSlider(
                title = "滑块尺寸",
                value = cfg.switch.thumbSizeDp,
                range = 16f..44f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateSwitch(false) { it.copy(thumbSizeDp = v) } },
            )
            glassSlider(
                title = "轨道宽度",
                value = cfg.switch.trackWidthDp,
                range = 24f..72f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateSwitch(false) { it.copy(trackWidthDp = v) } },
            )
            glassSlider(
                title = "轨道高度",
                value = cfg.switch.trackHeightDp,
                range = 16f..44f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateSwitch(false) { it.copy(trackHeightDp = v) } },
            )
            glassSlider(
                title = "开关禁用透明度",
                value = cfg.switch.enabledAlpha,
                range = 0.1f..1f,
                step = 0.01f,
                onChange = { v -> updateSwitch(false) { it.copy(enabledAlpha = v) } },
            )
            glassSlider(
                title = "轨道阴影高度",
                value = cfg.switch.trackElevationDp,
                range = 0f..16f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateSwitch(false) { it.copy(trackElevationDp = v) } },
            )
            glassSlider(
                title = "轨道透明度",
                value = cfg.switch.trackAlpha,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateSwitch(false) { it.copy(trackAlpha = v) } },
            )
            glassSlider(
                title = "轨道折射高度",
                value = cfg.switch.trackRefractionHeightDp,
                range = 0f..64f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateSwitch(false) { it.copy(trackRefractionHeightDp = v) } },
            )
            glassSlider(
                title = "轨道折射强度",
                value = cfg.switch.trackRefractionAmountDp,
                range = 0f..64f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateSwitch(false) { it.copy(trackRefractionAmountDp = v) } },
            )
            glassSlider(
                title = "轨道模糊半径",
                value = cfg.switch.trackBlurRadiusDp,
                range = 0f..20f,
                step = 0.5f,
                suffix = "dp",
                decimals = 1,
                onChange = { v -> updateSwitch(false) { it.copy(trackBlurRadiusDp = v) } },
            )
            glassSlider(
                title = "轨道饱和度",
                value = cfg.switch.trackSaturation,
                range = 0f..3f,
                step = 0.05f,
                onChange = { v -> updateSwitch(false) { it.copy(trackSaturation = v) } },
            )
            glassSlider(
                title = "轨道色散",
                value = cfg.switch.trackChromaticAberration,
                range = 0f..3f,
                step = 0.05f,
                onChange = { v -> updateSwitch(false) { it.copy(trackChromaticAberration = v) } },
            )
            glassSwitchRow(
                title = "轨道景深增强",
                checked = cfg.switch.trackDepthEffect,
                onChange = { v -> updateSwitch(true) { it.copy(trackDepthEffect = v) } },
            )
            glassSlider(
                title = "滑块阴影高度",
                value = cfg.switch.thumbElevationDp,
                range = 0f..16f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateSwitch(false) { it.copy(thumbElevationDp = v) } },
            )
            glassSlider(
                title = "滑块透明度",
                value = cfg.switch.thumbAlpha,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateSwitch(false) { it.copy(thumbAlpha = v) } },
            )
            glassSlider(
                title = "滑块折射高度",
                value = cfg.switch.thumbRefractionHeightDp,
                range = 0f..64f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateSwitch(false) { it.copy(thumbRefractionHeightDp = v) } },
            )
            glassSlider(
                title = "滑块折射强度",
                value = cfg.switch.thumbRefractionAmountDp,
                range = 0f..64f,
                step = 1f,
                suffix = "dp",
                decimals = 0,
                onChange = { v -> updateSwitch(false) { it.copy(thumbRefractionAmountDp = v) } },
            )
            glassSlider(
                title = "滑块模糊半径",
                value = cfg.switch.thumbBlurRadiusDp,
                range = 0f..20f,
                step = 0.5f,
                suffix = "dp",
                decimals = 1,
                onChange = { v -> updateSwitch(false) { it.copy(thumbBlurRadiusDp = v) } },
            )
            glassSlider(
                title = "滑块饱和度",
                value = cfg.switch.thumbSaturation,
                range = 0f..3f,
                step = 0.05f,
                onChange = { v -> updateSwitch(false) { it.copy(thumbSaturation = v) } },
            )
            glassSlider(
                title = "滑块色散",
                value = cfg.switch.thumbChromaticAberration,
                range = 0f..3f,
                step = 0.05f,
                onChange = { v -> updateSwitch(false) { it.copy(thumbChromaticAberration = v) } },
            )
            glassSwitchRow(
                title = "滑块景深增强",
                checked = cfg.switch.thumbDepthEffect,
                onChange = { v -> updateSwitch(true) { it.copy(thumbDepthEffect = v) } },
            )
            glassSlider(
                title = "滑块滑动弹簧阻尼",
                value = cfg.switch.thumbSpringDamping,
                range = 0.2f..1.2f,
                step = 0.01f,
                onChange = { v -> updateSwitch(false) { it.copy(thumbSpringDamping = v) } },
            )
            glassSlider(
                title = "滑块滑动弹簧刚度",
                value = cfg.switch.thumbSpringStiffness,
                range = 100f..2000f,
                step = 10f,
                decimals = 0,
                onChange = { v -> updateSwitch(false) { it.copy(thumbSpringStiffness = v) } },
            )
            glassColorRow(
                title = "开关选中轨道颜色",
                summary = "留空跟随主题 accent",
                currentHex = cfg.switch.checkedTrackColorHex,
                fallback = colors.accent,
                onPicked = { hex -> updateSwitch(true) { it.copy(checkedTrackColorHex = hex) } },
            )
            glassColorRow(
                title = "开关未选中轨道颜色",
                summary = "留空跟随主题 bottomBackground",
                currentHex = cfg.switch.uncheckedTrackColorHex,
                fallback = colors.bottomBackground,
                onPicked = { hex -> updateSwitch(true) { it.copy(uncheckedTrackColorHex = hex) } },
            )
            glassColorRow(
                title = "开关滑块颜色",
                summary = "默认白色",
                currentHex = cfg.switch.thumbColorHex,
                fallback = Color.White,
                onPicked = { hex -> updateSwitch(true) { it.copy(thumbColorHex = hex) } },
            )

            preferenceCategory("程序化兜底玻璃")
            glassSlider(
                title = "兜底 · 深色提亮混合",
                value = cfg.procedural.darkLightenMix,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateProcedural(false) { it.copy(darkLightenMix = v) } },
            )
            glassSlider(
                title = "兜底 · 浅色提亮混合",
                value = cfg.procedural.lightLightenMix,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateProcedural(false) { it.copy(lightLightenMix = v) } },
            )
            glassSlider(
                title = "兜底 · 顶部高光透明度（浅）",
                value = cfg.procedural.topHighlightAlphaLight,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateProcedural(false) { it.copy(topHighlightAlphaLight = v) } },
            )
            glassSlider(
                title = "兜底 · 顶部高光透明度（深）",
                value = cfg.procedural.topHighlightAlphaDark,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateProcedural(false) { it.copy(topHighlightAlphaDark = v) } },
            )
            glassSlider(
                title = "兜底 · 底部压暗透明度（浅）",
                value = cfg.procedural.bottomShadeAlphaLight,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateProcedural(false) { it.copy(bottomShadeAlphaLight = v) } },
            )
            glassSlider(
                title = "兜底 · 底部压暗透明度（深）",
                value = cfg.procedural.bottomShadeAlphaDark,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateProcedural(false) { it.copy(bottomShadeAlphaDark = v) } },
            )
            glassSlider(
                title = "兜底 · 白边顶部（浅）",
                value = cfg.procedural.rimTopAlphaLight,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateProcedural(false) { it.copy(rimTopAlphaLight = v) } },
            )
            glassSlider(
                title = "兜底 · 白边顶部（深）",
                value = cfg.procedural.rimTopAlphaDark,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateProcedural(false) { it.copy(rimTopAlphaDark = v) } },
            )
            glassSlider(
                title = "兜底 · 白边底部（浅）",
                value = cfg.procedural.rimBottomAlphaLight,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateProcedural(false) { it.copy(rimBottomAlphaLight = v) } },
            )
            glassSlider(
                title = "兜底 · 白边底部（深）",
                value = cfg.procedural.rimBottomAlphaDark,
                range = 0f..1f,
                step = 0.01f,
                onChange = { v -> updateProcedural(false) { it.copy(rimBottomAlphaDark = v) } },
            )
            glassSlider(
                title = "兜底 · 白边宽度",
                value = cfg.procedural.rimWidthDp,
                range = 0f..4f,
                step = 0.25f,
                suffix = "dp",
                decimals = 2,
                onChange = { v -> updateProcedural(false) { it.copy(rimWidthDp = v) } },
            )
        }
    }

    if (showExport) {
        val exportText = GlassConfigStore.exportJson()
        TextInputDialog(
            title = "导出液态玻璃配置",
            message = "完整 JSON（配置文件：${GlassConfigStore.fileName}）",
            initialValue = exportText,
            hint = "JSON",
            onConfirm = { text ->
                PlatformCapabilityProviders.get().copyToClipboard(text)
                Toasters.get().toast("已复制配置 JSON")
                showExport = false
            },
            onDismiss = { showExport = false },
        )
    }
    if (showImport) {
        TextInputDialog(
            title = "导入液态玻璃配置",
            message = "粘贴 ${GlassConfigStore.fileName} 的 JSON 内容，缺省字段自动回落默认值",
            hint = "JSON",
            onConfirm = { text ->
                if (GlassConfigStore.importJson(text)) {
                    Toasters.get().toast("已导入并应用")
                } else {
                    Toasters.get().toast("导入失败：${GlassConfigStore.loadError ?: "JSON 无效"}")
                }
                showImport = false
            },
            onDismiss = { showImport = false },
        )
    }
    if (showReset) {
        AppAlertDialog(
            onDismissRequest = { showReset = false },
            title = "恢复默认参数",
            message = "将把所有液态玻璃参数恢复为 3.26.12215 默认值，并重写 ${GlassConfigStore.fileName}，确定继续？",
            okButton = AlertButton(text = "确定") {
                GlassConfigStore.reset()
                Toasters.get().toast("已恢复默认液态玻璃参数")
            },
            cancelButton = AlertButton(text = "取消"),
        )
    }
}

@Composable
private fun GlassPreviewCard() {
    val cfg = GlassConfigStore.config
    val colors = AppTheme.colors
    val panel = cfg.panel
    val menu = cfg.menu
    val button = cfg.button
    Box(
        Modifier
            .fillMaxWidth()
            .height(190.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF2F6BFF), Color(0xFF7B3FE4), Color(0xFFFF6A88)),
                )
            ),
    ) {
        Text(
            text = "LIQUID GLASS",
            color = Color.White.copy(alpha = 0.22f),
            fontSize = 42.sp,
            modifier = Modifier.align(Alignment.Center),
        )
        Column(
            Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .size(button.iconButtonSizeDp.dp)
                        .liquidGlass(
                            shape = CircleShape,
                            color = colors.bottomBackground,
                            elevation = button.defaultElevationDp.dp,
                            alpha = button.defaultAlpha,
                            isDarkGlass = false,
                            useLocalBackdrop = false,
                            refractionHeight = button.refractionHeightDp.dp,
                            refractionAmount = button.refractionAmountDp.dp,
                            blurRadius = button.blurRadiusDp.dp,
                            useVibrancy = true,
                            chromaticAberration = button.chromaticAberration,
                            depthEffect = button.depthEffect,
                            buttonStyle = true,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("A", color = colors.primaryText, fontSize = 16.sp)
                }
                Box(
                    Modifier
                        .height(button.capsuleMinHeightDp.dp)
                        .liquidGlass(
                            shape = RoundedCornerShape(percent = 50),
                            color = colors.bottomBackground,
                            elevation = button.defaultElevationDp.dp,
                            alpha = button.defaultAlpha,
                            isDarkGlass = false,
                            useLocalBackdrop = false,
                            refractionHeight = button.refractionHeightDp.dp,
                            refractionAmount = button.refractionAmountDp.dp,
                            blurRadius = button.blurRadiusDp.dp,
                            useVibrancy = true,
                            chromaticAberration = button.chromaticAberration,
                            depthEffect = button.depthEffect,
                            buttonStyle = true,
                        )
                        .padding(horizontal = button.capsuleHorizontalPaddingDp.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("按钮", color = colors.primaryText, fontSize = 14.sp)
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .liquidGlass(
                            shape = RoundedCornerShape(menu.cornerRadiusDp.dp),
                            color = colors.bottomBackground,
                            elevation = menu.elevationDp.dp,
                            alpha = menu.alpha,
                            isDarkGlass = false,
                            useLocalBackdrop = false,
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text("菜单", color = colors.menuText, fontSize = 13.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiquidGlassSurface(
                    shape = RoundedCornerShape(panel.cornerRadiusDp.dp.coerceAtMost(16.dp)),
                    color = colors.fillet,
                    elevation = panel.defaultElevationDp.dp,
                    alpha = panel.defaultAlpha,
                    isDarkGlass = false,
                    useLocalBackdrop = false,
                ) {
                    Text(
                        text = "面板实时预览",
                        color = colors.primaryText,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                AppSwitch(checked = true, onCheckedChange = null)
            }
        }
    }
}
