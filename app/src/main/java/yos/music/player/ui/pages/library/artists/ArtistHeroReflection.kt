package yos.music.player.ui.pages.library.artists

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.hardware.HardwareBuffer
import android.os.Build
import androidx.annotation.RequiresApi
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 艺人页 Hero 倒影配方（头像→提取色的纵向过渡）：
 *
 * 取照片**最底部 [ArtistReflectionSourceFraction]（1/4）**那一条，关于照片底边翻转后
 * 纵向拉伸 [ArtistReflectionStretch] 倍（0.7 / 0.25 = 2.8:1）铺满整条带。接缝两侧同为
 * 照片底边那一行像素，无缝；横向保持 1:1，只有纵向被拉长。
 *
 * 为什么拉伸而不是 1:1 等比镜像：等比镜像等于在带内把照片下半部分原样再画一遍，
 * 人脸/logo 轮廓完整重复，模糊只把它糊成重影（观感「脏」）。纵向拉伸后轮廓被拖长成
 * 柔软色带，既保留照片的延续感，又不会读出「第二张脸」。
 *
 * 模糊引擎与顶栏同源：[ArtistHeroReflectionShader] 即 [yos.music.player.ui.widgets.basic]
 * TitleBarProgressiveBlur 的 32 点黄金角抖动多重采样 AGSL 渐进模糊（半径沿 y 以 t² 递增），
 * 经 RenderNode + RenderEffect + HardwareRenderer 在后台线程一次性烘焙成位图——
 * 滚动期间只做位图平移，零逐帧着色器成本（实时 RenderEffect 层每帧重执行着色器
 * 是此前滑动卡顿的根源）。
 *
 * 渐隐（alpha 溶入提取色）与模糊是**两条独立管线**：模糊在着色器里按半径公式算，
 * 渐隐在烘焙后用 DST_IN 打在位图 alpha 上，起点/幂次各自可调（见
 * [ArtistReflectionFadeStartFraction] / [ArtistReflectionFadePower]）。
 *
 * API < 33（无 AGSL）降级为高斯金字塔 + 逐像素连续 2D 三线性插值渐进模糊（[bakeHeroReflection] 内分支）。
 */
/**
 * 倒影带高占照片高的比例（0.7 = 照片高的七成）。
 *
 * v15：0.5 → 0.7。带子是渐进模糊的**下半程**，加长它才让「越来越糊」的路径真的走得更远；
 * 只抬起点不加长，等于把同一条曲线压进更短的行程，末端反而更容易看出截止。
 */
const val ArtistReflectionFraction = 0.7f

/**
 * 倒影截取的源高度占照片高的比例：取照片**最底部 1/4**。
 */
const val ArtistReflectionSourceFraction = 0.25f

/**
 * 倒影纵向拉伸倍率 = 带高 / 源高 = 0.7 / 0.25 = 2.8，即把底部 1/4 拉成 2.8:1。
 * 由 [ArtistReflectionFraction] 与 [ArtistReflectionSourceFraction] 相除得出，不单独配置。
 *
 * 拉伸越高，照片底缘的细节被拖得越薄（观感越「柔」而非「重影」）；这也是带子加长后
 * 不需要另加额外柔化就仍然好看的原因。
 */
val ArtistReflectionStretch: Float
    get() = ArtistReflectionFraction / ArtistReflectionSourceFraction

/**
 * 模糊起点：相对**照片高度**的比例（不是带高）。**只影响模糊**，不参与渐隐。
 *
 * 0.70 = 照片下 30% 起雾，往上完全锐利。
 *
 * v15：0（起点恰在照片底边）→ 0.70，即「往上延伸」。刻意按照片高而非带高定义：
 * 按带高定义时，带子一变长（见 [ArtistReflectionFraction]）起点就跟着往照片里钻
 * （0.6 倍带高在 0.7 带高上 = 42% 照片高，会糊到五官），两个参数互相耦合。
 * 锁在照片比例上，调带高不会移动这条边界。
 */
const val ArtistReflectionBlurStartPhotoFraction = 0.70f

/**
 * 模糊起点的像素坐标（layer 内 y 轴）。
 *
 * 起点**按照片高**定位而不是按带高：带子长度是另一个可调参数，若起点也写成带高的倍数，
 * 每次调带高都会连带把模糊往照片里推/往外拉（v15 调带高时踩过：同一份 0.6 倍带高，
 * 在 0.7 带上等于深入照片 42%，直接糊到五官）。所有着色器 uniform 都从这里取，别各写一份。
 */
internal fun artistReflectionBlurStartPx(photoHeightPx: Int): Float =
    photoHeightPx * ArtistReflectionBlurStartPhotoFraction

/**
 * 横屏左右镜像延伸截取的源宽度占居中主图宽度的比例：取左右外侧各 35% 翻转拉伸铺满两侧翼，
 * 避免把艺人正中五官完整镜像出「第二张脸」，同时保证接缝处像素 C0 连续。
 */
const val ArtistSideReflectionSourceFraction = 0.35f

/**
 * 横屏左右渐进模糊起点向居中主图内部延伸的比例（占居中主图宽度的 22%）：
 * 让镜像接缝落在已起雾区域内（接缝处约有 ~24% 模糊进度），彻底消去镜像折痕，
 * 同时保留主图中央 56% 区域的锐利主体。
 */
const val ArtistSideBlurInwardFraction = 0.22f

internal data class ArtistHeroHorizontalLayout(
    val centerLeftPx: Int,
    val centerWidthPx: Int,
    val centerRightPx: Int,
    val leftBlurStartPx: Float,
    val rightBlurStartPx: Float,
)

internal fun resolveArtistHeroHorizontalLayout(
    widthPx: Int,
    photoHeightPx: Int,
    extendSides: Boolean = false
): ArtistHeroHorizontalLayout {
    val safeW = widthPx.coerceAtLeast(1)
    val safeH = photoHeightPx.coerceAtLeast(1)
    if (!extendSides || safeW <= safeH) {
        return ArtistHeroHorizontalLayout(
            centerLeftPx = 0,
            centerWidthPx = safeW,
            centerRightPx = safeW,
            leftBlurStartPx = 0f,
            rightBlurStartPx = safeW.toFloat()
        )
    }
    val centerW = safeH
    val centerLeft = (safeW - centerW) / 2
    val centerRight = centerLeft + centerW
    val inward = centerW * ArtistSideBlurInwardFraction
    return ArtistHeroHorizontalLayout(
        centerLeftPx = centerLeft,
        centerWidthPx = centerW,
        centerRightPx = centerRight,
        leftBlurStartPx = (centerLeft + inward).coerceIn(0f, safeW.toFloat()),
        rightBlurStartPx = (centerRight - inward).coerceIn(0f, safeW.toFloat())
    )
}

internal fun artistHeroBlurProgression2D(
    x: Float,
    y: Float,
    widthPx: Int,
    photoHeightPx: Int,
    bandHeightPx: Int,
    extendSides: Boolean = false
): Float {
    val layout = resolveArtistHeroHorizontalLayout(widthPx, photoHeightPx, extendSides)
    val blurStartY = artistReflectionBlurStartPx(photoHeightPx)
    val bandBottom = (photoHeightPx + bandHeightPx).toFloat()
    val spanY = (bandBottom - blurStartY).coerceAtLeast(1f)
    val ty = ((y - blurStartY) / spanY).coerceIn(0f, 1f)
    val txLeft = if (layout.leftBlurStartPx > 0.5f) {
        ((layout.leftBlurStartPx - x) / layout.leftBlurStartPx).coerceIn(0f, 1f)
    } else 0f
    val rightSpan = widthPx.toFloat() - layout.rightBlurStartPx
    val txRight = if (rightSpan > 0.5f) {
        ((x - layout.rightBlurStartPx) / rightSpan).coerceIn(0f, 1f)
    } else 0f
    val tx = maxOf(txLeft, txRight)
    return 1f - (1f - tx) * (1f - ty)
}


/**
 * 渐隐上边界（100% 不透明处）：在照片底边**之上**、占倒影带高的比例。
 * 只影响 alpha 渐隐，与模糊解耦。0.5 时深入 hero 图下半部。
 */
const val ArtistReflectionFadeStartFraction = 0.5f

/**
 * 渐隐下边界（0% 透明处）：在照片底边**之下**、占倒影高的比例。只影响 alpha 渐隐。
 *
 * 0.24 对应该页「三圆钮行」播放键的中心（行上内边距 14dp + 按钮半径 32dp = 底边下 46dp，
 * 带高约 192dp → 46/192 ≈ 0.24）。即渐变到播放键中心处已完全透明，再往下是纯底色，
 * 播放键以下的倒影不再透出任何照片内容。
 *
 * v15 带高 0.5→0.7 后这个比例不变、绝对位置随带等比拉长：曲线形状（照片底边处 alpha
 * 仍 ≈ 0.54）与「起点在照片内 1/4 带高」都保持原样，只是整条渐隐也被拉长 1.4 倍——
 * 这正是「路径更长」要的效果。带尾落在照片底边下 ≈64dp（播放键竖向范围 14..78dp 之内），
 * 仍然在按钮里收净，不拖进「歌曲」区。
 */
const val ArtistReflectionFadeEndFraction = 0.24f

/**
 * 渐隐曲线幂次：`alpha = 1 − t^power`。**先慢后快**（照片尽量保持清晰，临近末尾才快速消隐）。
 *
 * 2.0 时前 1/4 只掉 6%（0.94）、后 1/4 掉 44%，即「慢慢开始、突然收尾」。
 * 1.0 是线性（各段等速），< 1 则是先快后慢——都不是这里要的观感。
 */
const val ArtistReflectionFadePower = 2f

/**
 * 倒影带底部（最糊处）的模糊半径，烘焙时换算成像素。
 *
 * 60 → 96（v12）：原值下带子中段只有约 15dp 半径（t² 增长前段太缓），观感「几乎没糊」。
 * 96 → 120（v15）：模糊路径从「照片底边→带底」（0.5 带高 = 192dp）拉长到
 * 照片下 30% + 整条 0.7 带（典型手机 384dp，正好翻倍），同一位置算出的 t 变小、
 * 半径随之变淡；上限提到 120dp 把这份稀释补回来，带底仍是「接近整条带高」的重糊。
 */
const val ArtistReflectionMaxBlurDp = 120f

/**
 * 模糊半径沿带的增长幂次：`radius = maxRadius · t^power`。
 *
 * 2.0（原值）前段增长极缓：t=0.5 时只有 25% 半径，整条带上半段几乎不糊。
 * 1.35（v12）t=0.5 有 39%、t=0.25 有 16%，前段就能看出模糊。
 * 1.1（v15）t=0.5 有 47%、t=0.25 有 22%：路径拉长后必须再放缓，否则中段仍是「微微发虚」，
 * 面积变大但看不出「越来越糊」。
 */
const val ArtistReflectionBlurPower = 1.1f

/**
 * 烘焙配方版本，必须拼进调用侧的缓存键（[yos.music.player.code.utils.artist.HeroBakeCache]）。
 * 改动着色器/渐隐/几何公式后 +1：磁盘缓存的键不含任何算法指纹，不换版会让旧的
 * 已烘焙 PNG 被无限期复用，等于这次修复在回访用户身上不可见。
 * v2：带内渐隐从着色器移到读回后的 DST_IN（硬件路径输出不透明，旧图带尾为实色）。
 * v3：渐隐与渐进模糊对齐到同一条路径（原先是带内 1→0.2 再 0.2→0 的两段式）。
 * v4：倒影改纵向拉伸（旧版为 1:1 等比镜像/平板薄切片），过渡起点移到照片底边附近。
 * v5：拉伸倍率改为自接缝 1:1 渐变到带底 2 倍（统一倍率会在接缝处留斜率折痕）。
 * v6：加大渐隐力度与长度——带高 0.5→0.68、渐隐幂次 t²→t^1.35。
 * v7：渐隐起点与模糊起点解耦，起点抬高到照片约 71% 处、幂次降到 0.9，带高 0.68→0.9。
 * v8：倒影改为截取照片底部 1/4 拉伸成 2:1（带高回到 0.5），删除分条绘制（条界锯齿）。
 * v9：渐隐改为线性（power=1）、上边界吃进 hero 内部 0.07 倍带高。
 * v10：渐隐两端整体上移——上边界 0.07→0.5（深入 hero 下半部），下边界改为可调 0.62。
 * v11：下边界抬到三圆钮行播放键中心（0.24），曲线改 t²「先慢后快」。
 * v12：加大渐进模糊——maxBlur 60→96dp、半径增长幂次 t²→t^1.35（前段就可见模糊）。
 * v13：倒影切片改「向内取整」，修掉接缝下方那条 1px 拉伸成的色差窄带（缝隙）。
 * v14：渐隐矩形画满到带底、靠 CLAMP 归零，删掉 CLEAR 补尾——原写法渐变（带 AA）
 *      与 CLEAR（无 AA）在 end 的小数边界上覆盖不一致，留下一条残留行（缝隙）。
 * v15：渐进模糊整体加长加大——起点按照片高抬到 0.70（照片下 30% 起雾）、带高 0.5→0.7、
 *      maxBlur 96→120dp、半径幂次 1.35→1.1（路径变长后补回中段浓度）。
 * v16：横屏适配——居中 1:1 主图 + 左右 35% 镜像延伸铺满屏宽 + 2D 渐进模糊（左右自内缩 22% 向边缘起雾）。
 * v17：API < 33 回退改用多遍可分离盒式高斯金字塔 + 逐像素连续 2D 三线性插值，消除 12×32 分块锯齿与离散层级台阶。
 */
const val ArtistHeroBakeRecipeVersion = 17

/**
 * 32 点黄金角抖动多重采样渐进模糊（移植自 TitleBarProgressiveBlur，去掉
 * tint/presence）。半径自 blurStart（照片下缘附近）与左右内缩起点向边缘以 2D 合成
 * 进度递增：接缝处已进入起雾区且像素 C0 连续。
 * 采样坐标 clamp 在图层内：输入出界是透明像素，不 clamp 会在边缘出现黑边。
 *
 * 带内内容由 [drawPhotoAndStretchedReflection] 预绘进图层：照片关于底边翻转后纵向
 * 拉伸铺满整条带，源 y=照片底边映射到底边本身，故接缝两侧同像素、模糊跨缝采样也连续。
 * 着色器因此只有一种模式，只需按图层边界 clamp。
 * 渐隐**不在着色器里做**：RenderEffect 的输出会合成进 ImageReader 的不透明硬件缓冲，
 * alpha 被固化成 255，带尾变成不透明实色（就是一条与提取色硬分割的纯色带）。
 * 着色器只负责采样与模糊，渐隐在 [applyReflectionFade] 里用 DST_IN 打在
 * 读回后的位图上，且与这里 blurStart → bandBottom 的路径逐点对齐。
 */
const val ArtistHeroReflectionShader = """
uniform shader content;
uniform float2 layerSize;
uniform float photoBottom;
uniform float bandBottom;
uniform float blurStart;
uniform float leftBlurStart;
uniform float rightBlurStart;
uniform float maxRadius;
uniform float blurPower;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

half4 main(float2 coord) {
    float2 bounds = max(layerSize - 1.0, float2(0.0));
    float spanY = max(bandBottom - blurStart, 1.0);
    float ty = clamp((coord.y - blurStart) / spanY, 0.0, 1.0);
    float txLeft = leftBlurStart > 0.5
        ? clamp((leftBlurStart - coord.x) / leftBlurStart, 0.0, 1.0)
        : 0.0;
    float rightSpan = layerSize.x - rightBlurStart;
    float txRight = rightSpan > 0.5
        ? clamp((coord.x - rightBlurStart) / rightSpan, 0.0, 1.0)
        : 0.0;
    float tx = max(txLeft, txRight);
    float t = 1.0 - (1.0 - tx) * (1.0 - ty);
    float radius = maxRadius * pow(t, blurPower);
    half4 color;
    if (radius < 0.5) {
        color = content.eval(clamp(coord, float2(0.0), bounds));
    } else {
        float h = hash12(coord);
        float2 dir = float2(cos(h * 6.2831853), sin(h * 6.2831853));
        float2 g = float2(cos(2.39996323), sin(2.39996323));
        half4 sum = half4(0.0);
        float wsum = 0.0;
        for (int i = 0; i < 32; i++) {
            float fi = float(i);
            float ff = (fi + 0.5) / 32.0;
            float r = radius * sqrt(ff);
            r *= 0.90 + 0.20 * fract(h * 93.9898 + fi * 0.7548776662);
            float2 o = dir * r;
            float w = exp(-ff / 0.85);
            half4 c = content.eval(clamp(coord + o, float2(0.0), bounds));
            sum += c * w;
            wsum += w;
            dir = float2(dir.x * g.x - dir.y * g.y, dir.x * g.y + dir.y * g.x);
        }
        color = wsum < 0.0001 ? content.eval(clamp(coord, float2(0.0), bounds)) : sum / wsum;
    }
    return color;
}
"""

/**
 * 去噪第二道（与 TitleBarProgressiveBlur 同款）：大半径下 32 采样会出现抖动细噪，
 * 8 点小半径盒式平均压噪，半径与局部模糊强度成正比。
 */
const val ArtistHeroDenoiseShader = """
uniform shader content;
uniform float2 layerSize;
uniform float photoBottom;
uniform float blurStart;
uniform float leftBlurStart;
uniform float rightBlurStart;
uniform float bandBottom;
uniform float maxRadius;
uniform float blurPower;

half4 main(float2 coord) {
    float2 bounds = max(layerSize - 1.0, float2(0.0));
    float spanY = max(bandBottom - blurStart, 1.0);
    float ty = clamp((coord.y - blurStart) / spanY, 0.0, 1.0);
    float txLeft = leftBlurStart > 0.5
        ? clamp((leftBlurStart - coord.x) / leftBlurStart, 0.0, 1.0)
        : 0.0;
    float rightSpan = layerSize.x - rightBlurStart;
    float txRight = rightSpan > 0.5
        ? clamp((coord.x - rightBlurStart) / rightSpan, 0.0, 1.0)
        : 0.0;
    float tx = max(txLeft, txRight);
    float t = 1.0 - (1.0 - tx) * (1.0 - ty);
    float r = maxRadius * pow(t, blurPower) * 0.18;
    float2 c0 = clamp(coord, float2(0.0), bounds);
    if (r < 0.4) {
        return content.eval(c0);
    }
    half4 sum = content.eval(c0);
    float wsum = 1.0;
    float2 dir = float2(1.0, 0.0);
    float2 g = float2(cos(0.7853981634), sin(0.7853981634));
    for (int i = 0; i < 8; i++) {
        float2 sc = clamp(coord + dir * r, float2(0.0), bounds);
        sum += content.eval(sc);
        wsum += 1.0;
        dir = float2(dir.x * g.x - dir.y * g.y, dir.x * g.y + dir.y * g.x);
    }
    return sum / wsum;
}
"""

/**
 * 画照片 + 拉伸倒影（横屏时居中 1:1 主图 + 左右外侧 35% 镜像拉伸铺满两侧翼）。
 *
 * 主图按 Crop 等比铺满居中框（竖屏为全宽，横屏为 1:1 正方），两侧翼取主图左右各 35%
 * 水平翻转拉伸至屏幕边缘，接缝处像素 C0 连续。
 *
 * 倒影：取可见照片**最底部 [ArtistReflectionSourceFraction]（1/4）**那一条，关于照片底边
 * 翻转后纵向拉伸铺满整条带（竖屏 2.8:1）。中区与两侧翼均用同一源纵向边界翻转绘制，
 * 横向与纵向接缝同步对齐。
 */
private fun drawPhotoAndStretchedReflection(
    canvas: Canvas,
    src: Bitmap,
    widthPx: Int,
    photoHeightPx: Int,
    bandHeightPx: Int,
    extendSides: Boolean
) {
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    val layout = resolveArtistHeroHorizontalLayout(widthPx, photoHeightPx, extendSides)
    val centerW = layout.centerWidthPx.toFloat()
    val photoH = photoHeightPx.toFloat()
    val scale = maxOf(centerW / src.width, photoH / src.height)
    val dw = src.width * scale
    val dh = src.height * scale
    val cropOffsetX = (centerW - dw) / 2f
    val cropOffsetY = (photoH - dh) / 2f
    val srcLeft = ceil(((-cropOffsetX) / dw * src.width).coerceIn(0f, src.width.toFloat())).toInt()
        .coerceIn(0, src.width - 1)
    val srcRight = floor(((centerW - cropOffsetX) / dw * src.width).coerceIn(0f, src.width.toFloat())).toInt()
        .coerceIn(srcLeft + 1, src.width)
    val srcTop = ceil(((-cropOffsetY) / dh * src.height).coerceIn(0f, src.height.toFloat())).toInt()
        .coerceIn(0, src.height - 1)
    val srcBottom = floor(((photoH - cropOffsetY) / dh * src.height).coerceIn(0f, src.height.toFloat())).toInt()
        .coerceIn(srcTop + 1, src.height)
    val srcSpanW = (srcRight - srcLeft).coerceAtLeast(1)
    val sideSliceW = (srcSpanW * ArtistSideReflectionSourceFraction).roundToInt().coerceAtLeast(1)
    val srcLeftSliceRight = (srcLeft + sideSliceW).coerceIn(srcLeft + 1, srcRight)
    val srcRightSliceLeft = (srcRight - sideSliceW).coerceIn(srcLeft, srcRight - 1)

    fun drawHorizontalTriplet(sTop: Int, sBottom: Int, dTop: Float, dBottom: Float) {
        canvas.drawBitmap(
            src,
            Rect(srcLeft, sTop, srcRight, sBottom),
            android.graphics.RectF(
                layout.centerLeftPx.toFloat(), dTop,
                layout.centerRightPx.toFloat(), dBottom
            ),
            paint
        )
        if (layout.centerLeftPx > 0) {
            canvas.save()
            canvas.translate(2f * layout.centerLeftPx, 0f)
            canvas.scale(-1f, 1f)
            canvas.drawBitmap(
                src,
                Rect(srcLeft, sTop, srcLeftSliceRight, sBottom),
                android.graphics.RectF(
                    layout.centerLeftPx.toFloat(), dTop,
                    (2 * layout.centerLeftPx).toFloat(), dBottom
                ),
                paint
            )
            canvas.restore()
        }
        if (layout.centerRightPx < widthPx) {
            canvas.save()
            canvas.translate(2f * layout.centerRightPx, 0f)
            canvas.scale(-1f, 1f)
            canvas.drawBitmap(
                src,
                Rect(srcRightSliceLeft, sTop, srcRight, sBottom),
                android.graphics.RectF(
                    (2 * layout.centerRightPx - widthPx).toFloat(), dTop,
                    layout.centerRightPx.toFloat(), dBottom
                ),
                paint
            )
            canvas.restore()
        }
    }

    canvas.save()
    canvas.clipRect(0f, 0f, widthPx.toFloat(), photoH)
    drawHorizontalTriplet(srcTop, srcBottom, 0f, photoH)
    canvas.restore()
    if (bandHeightPx <= 0) return

    val srcReflTop = (srcBottom - ((srcBottom - srcTop) * ArtistReflectionSourceFraction).roundToInt())
        .coerceIn(srcTop, srcBottom - 1)
    if (srcBottom <= srcReflTop) return
    canvas.save()
    canvas.translate(0f, 2f * photoHeightPx)
    canvas.scale(1f, -1f)
    drawHorizontalTriplet(
        sTop = srcReflTop,
        sBottom = srcBottom,
        dTop = (photoHeightPx - bandHeightPx).toFloat(),
        dBottom = photoH
    )
    canvas.restore()
}

/**
 * 烘焙「照片 + 纵向拉伸倒影」位图（宽 [widthPx]，上部 [photoHeightPx] 照片区、
 * 下部 [bandHeightPx] 倒影带）。API≥33 走 AGSL 真渐进模糊
 * （HardwareRenderer 离屏渲染，质量与顶栏同源）；否则退化为多遍可分离盒式高斯金字塔
 * + 逐像素连续 2D 三线性插值（近似质量，兼容 API < 33）。必须在后台线程调用。
 *
 * 带内渐隐统一在模糊之后由 [applyReflectionFade] 打在位图 alpha 上——硬件路径的
 * RenderEffect 输出只有不透明缓冲，着色器里的 alpha 会被丢弃（见 [ArtistHeroReflectionShader]）。
 */
fun bakeHeroReflection(
    src: Bitmap,
    widthPx: Int,
    photoHeightPx: Int,
    bandHeightPx: Int,
    maxBlurRadiusPx: Float,
    extendSides: Boolean = false
): Bitmap {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        // 渐隐失败（硬件位图无法复制）时整条硬件结果作废，回落到能保留 alpha 的软件路径
        val faded = runCatching {
            val hardware = ArtistHeroReflectionApi33.bake(
                src, widthPx, photoHeightPx, bandHeightPx, maxBlurRadiusPx, extendSides
            )
            applyReflectionFade(hardware, photoHeightPx, bandHeightPx)
        }.getOrNull()
        if (faded != null) return faded
        android.util.Log.w("ArtistDetail", "hero reflection: hardware bake/fade failed, falling back to smooth pyramid blur")
    }
    val pyramid = bakeWithSmoothPyramidBlur(
        src, widthPx, photoHeightPx, bandHeightPx, maxBlurRadiusPx, extendSides
    )
    return applyReflectionFade(pyramid, photoHeightPx, bandHeightPx) ?: pyramid
}

/**
 * 带内渐隐：上下边界分别由 [ArtistReflectionFadeStartFraction]（照片底边之上）与
 * [ArtistReflectionFadeEndFraction]（照片底边之下）控制，中间按
 * [ArtistReflectionFadePower] 过渡（1.0 = 线性）。
 *
 * 两端都能独立抬高/下压，故可整体上移整条渐变、也可单独收窄跨度——渐变不必被拉满
 * 整条倒影带，落差可以集中在有真实颜色差的一段上。
 *
 * 与模糊解耦：模糊起点由 [ArtistReflectionBlurStartPhotoFraction] 单独控制，调渐隐不会
 * 连带改动照片下缘的模糊程度。
 *
 * 用 DST_IN 直接打在位图 alpha 上（预乘语义下 SrcOver 到页面底色恰好是
 * 「照片色 → 提取色」的线性过渡）。位图不可变时先复制一份再打；复制不出来返回 null 让调用方回落。
 */
private fun applyReflectionFade(source: Bitmap, photoHeightPx: Int, bandHeightPx: Int): Bitmap? {
    val total = photoHeightPx + bandHeightPx
    if (bandHeightPx <= 0 || photoHeightPx <= 0) return source
    val out = if (source.isMutable) source else {
        val copy = runCatching { source.copy(Bitmap.Config.ARGB_8888, true) }.getOrNull()
            ?: return null
        runCatching { source.recycle() }
        copy
    }
    // 上边界在照片底边之上（吃进 hero），下边界在照片底边之下（带内），各自独立可调
    val start = photoHeightPx - bandHeightPx * ArtistReflectionFadeStartFraction
    val end = (photoHeightPx + bandHeightPx * ArtistReflectionFadeEndFraction)
        .coerceIn(start + 1f, total.toFloat())
    // alpha = 1 − t^power 曲线按 16 段折线近似：power=1（线性）时折线即精确直线
    val steps = 16
    val colors = IntArray(steps + 1)
    val positions = FloatArray(steps + 1)
    for (i in 0..steps) {
        val t = i.toFloat() / steps
        val a = ((1f - t.pow(ArtistReflectionFadePower)) * 255f).roundToInt().coerceIn(0, 255)
        colors[i] = (a shl 24) or 0x00FFFFFF
        positions[i] = t
    }
    val canvas = Canvas(out)
    val fade = Paint(Paint.ANTI_ALIAS_FLAG)
    fade.shader = android.graphics.LinearGradient(
        0f, start, 0f, end,
        colors, positions,
        android.graphics.Shader.TileMode.CLAMP
    )
    fade.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
    // 渐变矩形**画满到带底**，不画到 end 就停：positions 末位 1.0 对应 alpha=0，
    // CLAMP 会把该值一直延续到 total，故 end 以下天然全透明，不需要另画 CLEAR 补尾。
    //
    // 曾经的写法是「渐变画到 end + 另用无 AA 的 Paint 从 end 起 CLEAR」，两者在
    // end 这个小数坐标上抗锯齿不一致：渐变（带 AA）只覆盖了 floor(end) 那一行的
    // 76%，留下约 20% 不透明度的倒影内容；CLEAR（无 AA）按整数取整从 ceil(end) 才开始，
    // 那一行谁都没管到 → 屏幕上一条随 FadeEndFraction 平移的缝隙。画满整幅后
    // 不存在第二个矩形，也就不存在交接行。
    canvas.drawRect(0f, start, out.width.toFloat(), total.toFloat(), fade)
    fade.xfermode = null
    fade.shader = null
    return out
}

/**
 * API 33+ AGSL / HardwareRenderer 离屏烘焙隔离层：避免 RuntimeShader 等 API 33+
 * 类型进入低版本 ART 类的签名与直接校验路径。
 *
 * RenderNode 录制「照片+拉伸倒影」→ 挂 AGSL RenderEffect → HardwareRenderer 渲进
 * ImageReader 的硬件缓冲 → 回读成可变软件位图。整条链路与系统模糊材质同一实现，
 * RenderEffect 真实作用于像素内容（与 Paint.maskFilter 的掩码语义完全不同）。
 *
 * 返回软件位图而非硬件位图：着色器算出的 alpha 在合成进不透明缓冲时会被丢弃，
 * 所以渐隐必须由调用方在位图 alpha 上补（见 [applyReflectionFade]），而硬件位图不可写。
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object ArtistHeroReflectionApi33 {
    fun bake(
        src: Bitmap,
        widthPx: Int,
        photoHeightPx: Int,
        bandHeightPx: Int,
        maxBlurRadiusPx: Float,
        extendSides: Boolean
    ): Bitmap {
        val total = photoHeightPx + bandHeightPx
        val blurStart = artistReflectionBlurStartPx(photoHeightPx)
        val layout = resolveArtistHeroHorizontalLayout(widthPx, photoHeightPx, extendSides)
        val shader = RuntimeShader(ArtistHeroReflectionShader).apply {
            setFloatUniform("layerSize", widthPx.toFloat(), total.toFloat())
            setFloatUniform("photoBottom", photoHeightPx.toFloat())
            setFloatUniform("bandBottom", total.toFloat())
            setFloatUniform("blurStart", blurStart)
            setFloatUniform("leftBlurStart", layout.leftBlurStartPx)
            setFloatUniform("rightBlurStart", layout.rightBlurStartPx)
            setFloatUniform("maxRadius", maxBlurRadiusPx)
            setFloatUniform("blurPower", ArtistReflectionBlurPower)
        }
        val node = RenderNode("artistHeroBake").apply { setPosition(0, 0, widthPx, total) }
        val canvas = node.beginRecording(widthPx, total)
        drawPhotoAndStretchedReflection(canvas, src, widthPx, photoHeightPx, bandHeightPx, extendSides)
        node.endRecording()
        // 两道链式效果：32 采样渐进散焦 → 8 点去噪（大半径下抖动细噪必须压，
        // 与 TitleBarProgressiveBlur 的双 shader 管线同构）
        val blurEffect = RenderEffect.createRuntimeShaderEffect(shader, "content")
        val denoise = RuntimeShader(ArtistHeroDenoiseShader).apply {
            setFloatUniform("layerSize", widthPx.toFloat(), total.toFloat())
            setFloatUniform("photoBottom", photoHeightPx.toFloat())
            setFloatUniform("blurStart", blurStart)
            setFloatUniform("leftBlurStart", layout.leftBlurStartPx)
            setFloatUniform("rightBlurStart", layout.rightBlurStartPx)
            setFloatUniform("bandBottom", total.toFloat())
            setFloatUniform("maxRadius", maxBlurRadiusPx)
            setFloatUniform("blurPower", ArtistReflectionBlurPower)
        }
        val denoiseEffect = RenderEffect.createRuntimeShaderEffect(denoise, "content")
        node.setRenderEffect(RenderEffect.createChainEffect(blurEffect, denoiseEffect))
        val renderer = HardwareRenderer()
        val reader = android.media.ImageReader.newInstance(
            widthPx, total, PixelFormat.RGBA_8888, 1,
            HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE
        )
        try {
            renderer.setSurface(reader.surface)
            renderer.setContentRoot(node)
            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            var image: android.media.Image? = null
            // 死线放宽到 3s：GPU 繁忙（转场/滚动）时 acquireLatestImage 偶尔要等，1s 过紧会让
            // 烘焙概率性失败（调用方 getOrNull → 无倒影硬衔接）。正常情况 syncAndDraw 后即取到。
            val deadline = android.os.SystemClock.uptimeMillis() + 3000
            while (image == null && android.os.SystemClock.uptimeMillis() < deadline) {
                image = reader.acquireLatestImage()
                if (image == null) Thread.sleep(4)
            }
            val hardwareBuffer = image?.hardwareBuffer
                ?: throw IllegalStateException("hero bake: no image from HardwareRenderer")
            val bitmap = Bitmap.wrapHardwareBuffer(hardwareBuffer, ColorSpace.get(ColorSpace.Named.SRGB))
                ?: throw IllegalStateException("hero bake: wrapHardwareBuffer failed")
            // 必须在 image.close() 之前回读成可变软件位图：后续 DST_IN 渐隐要写入 alpha，
            // 且硬件缓冲释放后再复制会失败。复制只做一次（这里），applyReflectionFade 原地打。
            val software = bitmap.copy(Bitmap.Config.ARGB_8888, true)
                ?: throw IllegalStateException("hero bake: copy to ARGB_8888 failed")
            bitmap.recycle()
            image.close()
            return software
        } finally {
            renderer.setSurface(null)
            renderer.destroy()
            reader.close()
        }
    }
}

internal data class PyramidLevelSpec(
    val downsample: Int,
    val passes: Int,
    val radius: Int,
    val effectiveBlurRadiusPx: Float
)

internal val SmoothPyramidLevels: Array<PyramidLevelSpec> = arrayOf(
    PyramidLevelSpec(downsample = 1, passes = 0, radius = 0, effectiveBlurRadiusPx = 0f),
    PyramidLevelSpec(downsample = 2, passes = 1, radius = 1, effectiveBlurRadiusPx = 3.7f),
    PyramidLevelSpec(downsample = 4, passes = 2, radius = 1, effectiveBlurRadiusPx = 10.2f),
    PyramidLevelSpec(downsample = 4, passes = 3, radius = 2, effectiveBlurRadiusPx = 21.2f),
    PyramidLevelSpec(downsample = 4, passes = 3, radius = 4, effectiveBlurRadiusPx = 38.5f),
    PyramidLevelSpec(downsample = 8, passes = 3, radius = 4, effectiveBlurRadiusPx = 77.1f),
    PyramidLevelSpec(downsample = 8, passes = 3, radius = 8, effectiveBlurRadiusPx = 146.1f),
    PyramidLevelSpec(downsample = 8, passes = 3, radius = 15, effectiveBlurRadiusPx = 266.5f)
)

internal class PixelBuffer(
    val pixels: IntArray,
    val width: Int,
    val height: Int
)

internal fun downsample2x(src: PixelBuffer): PixelBuffer {
    val sw = src.width.coerceAtLeast(1)
    val sh = src.height.coerceAtLeast(1)
    val dw = (sw / 2).coerceAtLeast(1)
    val dh = (sh / 2).coerceAtLeast(1)
    val srcPixels = src.pixels
    val dst = IntArray(dw * dh)
    for (dy in 0 until dh) {
        val sy0 = (dy * 2).coerceAtMost(sh - 1)
        val sy1 = (sy0 + 1).coerceAtMost(sh - 1)
        val row0 = sy0 * sw
        val row1 = sy1 * sw
        val dstRow = dy * dw
        for (dx in 0 until dw) {
            val sx0 = (dx * 2).coerceAtMost(sw - 1)
            val sx1 = (sx0 + 1).coerceAtMost(sw - 1)
            val c00 = srcPixels[row0 + sx0]
            val c10 = srcPixels[row0 + sx1]
            val c01 = srcPixels[row1 + sx0]
            val c11 = srcPixels[row1 + sx1]
            val r = (((c00 ushr 16) and 0xFF) + ((c10 ushr 16) and 0xFF) +
                ((c01 ushr 16) and 0xFF) + ((c11 ushr 16) and 0xFF) + 2) ushr 2
            val g = (((c00 ushr 8) and 0xFF) + ((c10 ushr 8) and 0xFF) +
                ((c01 ushr 8) and 0xFF) + ((c11 ushr 8) and 0xFF) + 2) ushr 2
            val b = ((c00 and 0xFF) + (c10 and 0xFF) +
                (c01 and 0xFF) + (c11 and 0xFF) + 2) ushr 2
            dst[dstRow + dx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
    return PixelBuffer(dst, dw, dh)
}

internal fun boxBlurSeparable(
    pixels: IntArray,
    scratch: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    passes: Int
) {
    if (radius <= 0 || passes <= 0 || width <= 0 || height <= 0) return
    val div = 2 * radius + 1
    val halfDiv = div ushr 1
    repeat(passes) {
        for (y in 0 until height) {
            val rowOff = y * width
            val first = pixels[rowOff]
            var rSum = ((first ushr 16) and 0xFF) * (radius + 1)
            var gSum = ((first ushr 8) and 0xFF) * (radius + 1)
            var bSum = (first and 0xFF) * (radius + 1)
            for (k in 1..radius) {
                val c = pixels[rowOff + k.coerceAtMost(width - 1)]
                rSum += (c ushr 16) and 0xFF
                gSum += (c ushr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (x in 0 until width) {
                val r = (rSum + halfDiv) / div
                val g = (gSum + halfDiv) / div
                val b = (bSum + halfDiv) / div
                scratch[rowOff + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                val addC = pixels[rowOff + (x + radius + 1).coerceAtMost(width - 1)]
                val subC = pixels[rowOff + (x - radius).coerceAtLeast(0)]
                rSum += ((addC ushr 16) and 0xFF) - ((subC ushr 16) and 0xFF)
                gSum += ((addC ushr 8) and 0xFF) - ((subC ushr 8) and 0xFF)
                bSum += (addC and 0xFF) - (subC and 0xFF)
            }
        }
        for (x in 0 until width) {
            val first = scratch[x]
            var rSum = ((first ushr 16) and 0xFF) * (radius + 1)
            var gSum = ((first ushr 8) and 0xFF) * (radius + 1)
            var bSum = (first and 0xFF) * (radius + 1)
            for (k in 1..radius) {
                val c = scratch[k.coerceAtMost(height - 1) * width + x]
                rSum += (c ushr 16) and 0xFF
                gSum += (c ushr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (y in 0 until height) {
                val r = (rSum + halfDiv) / div
                val g = (gSum + halfDiv) / div
                val b = (bSum + halfDiv) / div
                pixels[y * width + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                val addC = scratch[(y + radius + 1).coerceAtMost(height - 1) * width + x]
                val subC = scratch[(y - radius).coerceAtLeast(0) * width + x]
                rSum += ((addC ushr 16) and 0xFF) - ((subC ushr 16) and 0xFF)
                gSum += ((addC ushr 8) and 0xFF) - ((subC ushr 8) and 0xFF)
                bSum += (addC and 0xFF) - (subC and 0xFF)
            }
        }
    }
}

internal fun continuousPyramidLod(
    t: Float,
    maxBlurRadiusPx: Float,
    levelRadii: FloatArray
): Float {
    if (t <= 0f || maxBlurRadiusPx < 0.5f || levelRadii.size <= 1) return 0f
    val r = maxBlurRadiusPx * t.coerceIn(0f, 1f).pow(ArtistReflectionBlurPower)
    if (r >= levelRadii.last()) return levelRadii.lastIndex.toFloat()
    if (r <= levelRadii[1]) return (r / levelRadii[1]).coerceIn(0f, 1f)
    for (k in 1 until levelRadii.lastIndex) {
        val rLo = levelRadii[k]
        val rHi = levelRadii[k + 1]
        if (r <= rHi) {
            return k + (ln((r / rLo).toDouble()) / ln((rHi / rLo).toDouble())).toFloat().coerceIn(0f, 1f)
        }
    }
    return levelRadii.lastIndex.toFloat()
}

private class HorizontalSampleTable(
    val bw: Int,
    val bh: Int,
    val x0: IntArray,
    val x1: IntArray,
    val fx: IntArray
)

private fun buildHorizontalSampleTable(widthPx: Int, bw: Int, bh: Int): HorizontalSampleTable {
    val x0 = IntArray(widthPx)
    val x1 = IntArray(widthPx)
    val fx = IntArray(widthPx)
    val maxX = (bw - 1).coerceAtLeast(0)
    val maxXf = maxX.toFloat()
    for (x in 0 until widthPx) {
        val u = ((x + 0.5f) * bw / widthPx - 0.5f).coerceIn(0f, maxXf)
        val ix0 = floor(u).toInt().coerceIn(0, maxX)
        x0[x] = ix0
        x1[x] = (ix0 + 1).coerceAtMost(maxX)
        fx[x] = ((u - ix0) * 256f + 0.5f).toInt().coerceIn(0, 256)
    }
    return HorizontalSampleTable(bw, bh, x0, x1, fx)
}

private fun sampleBilinearFixed(
    buf: IntArray,
    bw: Int,
    x0: Int,
    x1: Int,
    fx: Int,
    y0: Int,
    y1: Int,
    fy: Int
): Int {
    val row0 = y0 * bw
    val row1 = y1 * bw
    val c00 = buf[row0 + x0]
    val c10 = buf[row0 + x1]
    val c01 = buf[row1 + x0]
    val c11 = buf[row1 + x1]
    val invFx = 256 - fx
    val invFy = 256 - fy
    val w00 = invFx * invFy
    val w10 = fx * invFy
    val w01 = invFx * fy
    val w11 = fx * fy
    val r = (((c00 ushr 16) and 0xFF) * w00 + ((c10 ushr 16) and 0xFF) * w10 +
        ((c01 ushr 16) and 0xFF) * w01 + ((c11 ushr 16) and 0xFF) * w11 + 32768) ushr 16
    val g = (((c00 ushr 8) and 0xFF) * w00 + ((c10 ushr 8) and 0xFF) * w10 +
        ((c01 ushr 8) and 0xFF) * w01 + ((c11 ushr 8) and 0xFF) * w11 + 32768) ushr 16
    val b = ((c00 and 0xFF) * w00 + (c10 and 0xFF) * w10 +
        (c01 and 0xFF) * w01 + (c11 and 0xFF) * w11 + 32768) ushr 16
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

internal fun applySmoothPyramidBlurPixels(
    pixels: IntArray,
    widthPx: Int,
    photoHeightPx: Int,
    bandHeightPx: Int,
    maxBlurRadiusPx: Float,
    extendSides: Boolean = false
) {
    val total = photoHeightPx + bandHeightPx
    if (widthPx <= 0 || total <= 0 || maxBlurRadiusPx < 0.5f || pixels.size < widthPx * total) return

    var maxBuiltLevel = SmoothPyramidLevels.lastIndex
    for (k in 1 until SmoothPyramidLevels.size) {
        if (SmoothPyramidLevels[k].effectiveBlurRadiusPx >= maxBlurRadiusPx) {
            maxBuiltLevel = k
            break
        }
    }

    val base = PixelBuffer(pixels, widthPx, total)
    val half = downsample2x(base)
    val quarter = if (maxBuiltLevel >= 2) downsample2x(half) else null
    val eighth = if (maxBuiltLevel >= 5) downsample2x(quarter!!) else null

    val scratch = IntArray(half.pixels.size)
    val levels = arrayOfNulls<PixelBuffer>(maxBuiltLevel + 1)
    for (k in 1..maxBuiltLevel) {
        val spec = SmoothPyramidLevels[k]
        val srcBuf = when (spec.downsample) {
            2 -> half
            4 -> quarter!!
            else -> eighth!!
        }
        val bufPixels = srcBuf.pixels.copyOf()
        boxBlurSeparable(bufPixels, scratch, srcBuf.width, srcBuf.height, spec.radius, spec.passes)
        levels[k] = PixelBuffer(bufPixels, srcBuf.width, srcBuf.height)
    }

    val layout = resolveArtistHeroHorizontalLayout(widthPx, photoHeightPx, extendSides)
    val blurStartY = artistReflectionBlurStartPx(photoHeightPx)
    val spanY = (total - blurStartY).coerceAtLeast(1f)
    val rightSpan = widthPx.toFloat() - layout.rightBlurStartPx
    val invTx = FloatArray(widthPx) { x ->
        val px = x + 0.5f
        val txLeft = if (layout.leftBlurStartPx > 0.5f) {
            ((layout.leftBlurStartPx - px) / layout.leftBlurStartPx).coerceIn(0f, 1f)
        } else 0f
        val txRight = if (rightSpan > 0.5f) {
            ((px - layout.rightBlurStartPx) / rightSpan).coerceIn(0f, 1f)
        } else 0f
        1f - maxOf(txLeft, txRight)
    }
    val invTy = FloatArray(total) { y ->
        val py = y + 0.5f
        val ty = ((py - blurStartY) / spanY).coerceIn(0f, 1f)
        1f - ty
    }

    val levelRadii = FloatArray(maxBuiltLevel + 1) { SmoothPyramidLevels[it].effectiveBlurRadiusPx }
    val lodLut = FloatArray(1024) { i ->
        continuousPyramidLod(i / 1023f, maxBlurRadiusPx, levelRadii).coerceIn(0f, maxBuiltLevel.toFloat())
    }

    val halfTable = buildHorizontalSampleTable(widthPx, half.width, half.height)
    val quarterTable = quarter?.let { buildHorizontalSampleTable(widthPx, it.width, it.height) }
    val eighthTable = eighth?.let { buildHorizontalSampleTable(widthPx, it.width, it.height) }
    val levelTables = arrayOfNulls<HorizontalSampleTable>(maxBuiltLevel + 1)
    for (k in 1..maxBuiltLevel) {
        levelTables[k] = when (SmoothPyramidLevels[k].downsample) {
            2 -> halfTable
            4 -> quarterTable!!
            else -> eighthTable!!
        }
    }

    val levelY0 = IntArray(maxBuiltLevel + 1)
    val levelY1 = IntArray(maxBuiltLevel + 1)
    val levelFy = IntArray(maxBuiltLevel + 1)

    for (y in 0 until total) {
        val invTY = invTy[y]
        val pyCenter = y + 0.5f

        val halfMaxY = (half.height - 1).coerceAtLeast(0)
        val hv = (pyCenter * half.height / total - 0.5f).coerceIn(0f, halfMaxY.toFloat())
        val hy0 = floor(hv).toInt().coerceIn(0, halfMaxY)
        val hy1 = (hy0 + 1).coerceAtMost(halfMaxY)
        val hfy = ((hv - hy0) * 256f + 0.5f).toInt().coerceIn(0, 256)

        var qy0 = 0
        var qy1 = 0
        var qfy = 0
        if (quarter != null) {
            val qMaxY = (quarter.height - 1).coerceAtLeast(0)
            val qv = (pyCenter * quarter.height / total - 0.5f).coerceIn(0f, qMaxY.toFloat())
            qy0 = floor(qv).toInt().coerceIn(0, qMaxY)
            qy1 = (qy0 + 1).coerceAtMost(qMaxY)
            qfy = ((qv - qy0) * 256f + 0.5f).toInt().coerceIn(0, 256)
        }

        var ey0 = 0
        var ey1 = 0
        var efy = 0
        if (eighth != null) {
            val eMaxY = (eighth.height - 1).coerceAtLeast(0)
            val ev = (pyCenter * eighth.height / total - 0.5f).coerceIn(0f, eMaxY.toFloat())
            ey0 = floor(ev).toInt().coerceIn(0, eMaxY)
            ey1 = (ey0 + 1).coerceAtMost(eMaxY)
            efy = ((ev - ey0) * 256f + 0.5f).toInt().coerceIn(0, 256)
        }

        for (k in 1..maxBuiltLevel) {
            when (SmoothPyramidLevels[k].downsample) {
                2 -> {
                    levelY0[k] = hy0; levelY1[k] = hy1; levelFy[k] = hfy
                }
                4 -> {
                    levelY0[k] = qy0; levelY1[k] = qy1; levelFy[k] = qfy
                }
                else -> {
                    levelY0[k] = ey0; levelY1[k] = ey1; levelFy[k] = efy
                }
            }
        }

        val rowOff = y * widthPx
        for (x in 0 until widthPx) {
            val t = 1f - invTx[x] * invTY
            if (t <= 0f) continue

            val scaledT = (t * 1023f).coerceIn(0f, 1023f)
            val lutIdx = scaledT.toInt().coerceAtMost(1022)
            val lutFrac = scaledT - lutIdx
            val lod = (lodLut[lutIdx] + (lodLut[lutIdx + 1] - lodLut[lutIdx]) * lutFrac)
                .coerceIn(0f, maxBuiltLevel.toFloat())

            val lo = lod.toInt().coerceIn(0, maxBuiltLevel - 1)
            val hi = lo + 1
            val alpha256 = ((lod - lo) * 256f + 0.5f).toInt().coerceIn(0, 256)
            val invAlpha256 = 256 - alpha256

            val cLo = if (lo == 0) {
                pixels[rowOff + x]
            } else {
                val tbl = levelTables[lo]!!
                sampleBilinearFixed(
                    levels[lo]!!.pixels, tbl.bw,
                    tbl.x0[x], tbl.x1[x], tbl.fx[x],
                    levelY0[lo], levelY1[lo], levelFy[lo]
                )
            }
            val tblHi = levelTables[hi]!!
            val cHi = sampleBilinearFixed(
                levels[hi]!!.pixels, tblHi.bw,
                tblHi.x0[x], tblHi.x1[x], tblHi.fx[x],
                levelY0[hi], levelY1[hi], levelFy[hi]
            )

            val r = (((cLo ushr 16) and 0xFF) * invAlpha256 + ((cHi ushr 16) and 0xFF) * alpha256 + 128) ushr 8
            val g = (((cLo ushr 8) and 0xFF) * invAlpha256 + ((cHi ushr 8) and 0xFF) * alpha256 + 128) ushr 8
            val b = ((cLo and 0xFF) * invAlpha256 + (cHi and 0xFF) * alpha256 + 128) ushr 8
            pixels[rowOff + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
}

/**
 * API < 33 回退：多遍可分离盒式高斯金字塔 + 逐像素连续 2D 三线性插值。
 * 消除旧版 64× 粗暴降采样方块感、整数等级硬台阶及 12×32 分块锯齿。
 * 注意 Paint.maskFilter(BlurMaskFilter) 只模糊图元边缘掩码、不可用作内容模糊。
 */
private fun bakeWithSmoothPyramidBlur(
    src: Bitmap,
    widthPx: Int,
    photoHeightPx: Int,
    bandHeightPx: Int,
    maxBlurRadiusPx: Float,
    extendSides: Boolean
): Bitmap {
    val total = photoHeightPx + bandHeightPx
    val out = Bitmap.createBitmap(widthPx, total, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    drawPhotoAndStretchedReflection(canvas, src, widthPx, photoHeightPx, bandHeightPx, extendSides)

    val pixels = IntArray(widthPx * total)
    out.getPixels(pixels, 0, widthPx, 0, 0, widthPx, total)
    applySmoothPyramidBlurPixels(
        pixels = pixels,
        widthPx = widthPx,
        photoHeightPx = photoHeightPx,
        bandHeightPx = bandHeightPx,
        maxBlurRadiusPx = maxBlurRadiusPx,
        extendSides = extendSides
    )
    out.setPixels(pixels, 0, widthPx, 0, 0, widthPx, total)
    // 带内渐隐由 bakeHeroReflection 末尾统一施加（见 applyReflectionFade）
    return out
}
