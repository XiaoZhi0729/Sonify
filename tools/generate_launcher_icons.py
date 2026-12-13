"""生成桌面图标资源（自定义应用图标功能）。

用法：
    python tools/generate_launcher_icons.py --src <源图目录> [--out <res 目录>]

输入：13 张 1:1 的图标设计稿（整幅图即图标：渐变/材质背景 + 居中的 Logo）。
输出（均写入 --out，默认 app/src/main/res）：
    drawable-nodpi/launcher_icon_<key>.webp           自适应图标前景层（整幅设计稿缩放到可见区并外延背景）
    drawable-nodpi/launcher_icon_<key>_preview.webp   设置页预览图
    mipmap-nodpi/ic_launcher_<key>.webp               Android 8.0 以下的桌面图标（平滑圆角）
    mipmap-anydpi-v26/ic_launcher_<key>.xml           自适应图标
    values/launcher_icons.xml                         各图标前景层底色

自适应图标规格：图层 108，桌面蒙版只露出中央 72。设计稿整幅放到中央 72 的内接正方形里，
四周用设计稿自身的模糊放大版补齐背景，保证 Logo 不被圆形/圆角方形蒙版裁切。
"""
import argparse
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

# (资源键名, 源图文件名)，顺序即设置页的展示顺序
ICONS = [
    ("gold", "Gemini_Generated_Image_4i5aaw4i5aaw4i5a.jpeg"),
    ("green", "Gemini_Generated_Image_919tyu919tyu919t.jpeg"),
    ("amber", "Gemini_Generated_Image_owitj8owitj8owit.jpeg"),
    ("graphite", "Gemini_Generated_Image_jajl2jjajl2jjajl (1).jpeg"),
    ("obsidian", "Gemini_Generated_Image_jajl2jjajl2jjajl.jpeg"),
    ("neon", "Gemini_Generated_Image_52lb052lb052lb05 (3).jpeg"),
    ("indigo", "Gemini_Generated_Image_52lb052lb052lb05 (2).jpeg"),
    ("violet", "Gemini_Generated_Image_52lb052lb052lb05 (1).jpeg"),
    ("taupe", "Gemini_Generated_Image_52lb052lb052lb05.jpeg"),
    ("sakura", "Gemini_Generated_Image_qpz61eqpz61eqpz6.jpeg"),
    ("rainbow", "Gemini_Generated_Image_e30yu1e30yu1e30y.jpeg"),
    ("vinyl", "Gemini_Generated_Image_4i5aaw4i5aaw4i5a (1).jpeg"),
    ("blueprint", "Gemini_Generated_Image_iqoqariqoqariqoq.jpeg"),
    ("dots_light", "Gemini_Generated_Image_84x9xt84x9xt84x9 (1).jpeg"),
    ("dots_dark", "Gemini_Generated_Image_84x9xt84x9xt84x9 (2).jpeg"),
    ("dots_red", "Gemini_Generated_Image_84x9xt84x9xt84x9.jpeg"),
    ("prism", "Gemini_Generated_Image_ibzneibzneibznei.jpeg"),
]

BASE_SIZE = 1080  # 设计稿统一缩放到的边长
LAYER_SIZE = 648  # 前景层输出边长（108dp 的 6 倍）
PREVIEW_SIZE = 480  # 设置页最大预览 92dp，按 4.x 倍密度取整留余量
LEGACY_SIZE = 192
LEGACY_SMOOTHNESS = 5.0  # 超椭圆指数，越大越接近直角；5 即 iOS 图标的方圆外形
OUTER_SCALE = 108 / 72  # 前景层画布 = 设计稿边长 × 该倍数，设计稿正好落在中央 72 的内接正方形
BACK_BLUR_RATIO = 0.03
EDGE_FEATHER = 8

ADAPTIVE_XML = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/launcher_icon_{key}_back" />
    <foreground android:drawable="@drawable/launcher_icon_{key}" />
</adaptive-icon>
"""


def build_layer(img: Image.Image) -> Image.Image:
    """整幅设计稿居中放进前景层画布，四周用模糊放大版补背景。"""
    size = img.size[0]
    canvas = int(round(size * OUTER_SCALE))
    margin = (canvas - size) // 2
    # 画布外侧用设计稿边缘像素向外延展，再做模糊，得到与边缘同色的背景
    extended = np.pad(np.asarray(img), ((margin, margin), (margin, margin), (0, 0)), mode="edge")
    smeared = Image.fromarray(extended).filter(ImageFilter.GaussianBlur(size * BACK_BLUR_RATIO))

    mask = Image.new("L", (canvas, canvas), 0)
    ImageDraw.Draw(mask).rectangle((margin, margin, canvas - margin, canvas - margin), fill=255)
    mask = mask.filter(ImageFilter.GaussianBlur(EDGE_FEATHER)).crop((margin, margin, margin + size, margin + size))
    smeared.paste(img, (margin, margin), mask)
    return smeared


def edge_mean_color(img: Image.Image) -> str:
    """取图像最外圈像素的均值色。"""
    px = np.asarray(img, dtype=np.float64)
    band = max(2, img.size[0] // 100)
    ring = np.concatenate([px[:band].reshape(-1, 3), px[-band:].reshape(-1, 3),
                            px[:, :band].reshape(-1, 3), px[:, -band:].reshape(-1, 3)])
    r, g, b = ring.mean(axis=0).round().astype(int)
    return f"#{r:02X}{g:02X}{b:02X}"


def rounded_icon(img: Image.Image) -> Image.Image:
    """给图标加平滑圆角透明边：整幅外形取超椭圆，没有普通圆弧在切点处的生硬转折。"""
    size = img.size[0]
    big = size * 4
    half = big / 2
    ys, xs = np.mgrid[0:big, 0:big].astype(np.float64)
    value = (np.abs(xs - half + 0.5) / half) ** LEGACY_SMOOTHNESS + \
        (np.abs(ys - half + 0.5) / half) ** LEGACY_SMOOTHNESS
    mask = Image.fromarray(np.where(value <= 1.0, 255, 0).astype(np.uint8), "L")
    mask = mask.filter(ImageFilter.GaussianBlur(1.5)).resize((size, size), Image.LANCZOS)
    out = img.convert("RGBA")
    out.putalpha(mask)
    return out


def save_lossy(img: Image.Image, path: Path) -> None:
    img.convert("RGB").save(path, "WEBP", quality=82, method=6)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--src", required=True, help="源图所在目录")
    parser.add_argument("--out", default=str(Path(__file__).resolve().parents[1] / "app/src/main/res"),
                        help="res 目录")
    args = parser.parse_args()

    src_dir = Path(args.src)
    res_dir = Path(args.out)
    dirs = {
        "drawable": res_dir / "drawable-nodpi",
        "mipmap": res_dir / "mipmap-nodpi",
        "adaptive": res_dir / "mipmap-anydpi-v26",
        "values": res_dir / "values",
    }
    for path in dirs.values():
        path.mkdir(parents=True, exist_ok=True)

    colors = []
    for key, file_name in ICONS:
        source = Image.open(src_dir / file_name).convert("RGB")
        if source.size[0] != source.size[1]:
            raise ValueError(f"{file_name} 不是 1:1 方图: {source.size}")
        img = source.resize((BASE_SIZE, BASE_SIZE), Image.LANCZOS)

        layer = build_layer(img)
        save_lossy(layer.resize((LAYER_SIZE, LAYER_SIZE), Image.LANCZOS),
                   dirs["drawable"] / f"launcher_icon_{key}.webp")
        save_lossy(img.resize((PREVIEW_SIZE, PREVIEW_SIZE), Image.LANCZOS),
                   dirs["drawable"] / f"launcher_icon_{key}_preview.webp")
        rounded_icon(img.resize((LEGACY_SIZE, LEGACY_SIZE), Image.LANCZOS)).save(
            dirs["mipmap"] / f"ic_launcher_{key}.webp", "WEBP", lossless=True, method=6)
        (dirs["adaptive"] / f"ic_launcher_{key}.xml").write_text(
            ADAPTIVE_XML.format(key=key), encoding="utf-8")
        colors.append(f'    <color name="launcher_icon_{key}_back">{edge_mean_color(layer)}</color>')

    colors_xml = ('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + "\n".join(colors) + "\n</resources>\n")
    (dirs["values"] / "launcher_icons.xml").write_text(colors_xml, encoding="utf-8")
    print(f"已生成 {len(ICONS)} 套图标资源 -> {res_dir}")


if __name__ == "__main__":
    main()
