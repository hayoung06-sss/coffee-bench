import java.awt.*;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;

/**
 * CoffeeBench 앱 아이콘 생성기.
 *
 * 공통 요소: 에스프레소 원(크레마 테두리) 안에 가운데 정렬한 둥근 굵은 "CB"와, 그 아래 자 눈금
 * (실제 크기를 재는 앱이라는 표시). 바탕은 디자인마다 다르다.
 *   swirl: 연갈색 둥근 사각형 + 라테 아트 소용돌이
 *   cup  : 위에서 본 커피잔(잔 테두리 + 손잡이)
 *
 * 실행: java tools/icon/IconGen.java <swirl|cup> <출력 폴더>
 * 출력: icon.svg, icon-<크기>.png, icon.ico, android/ic_launcher_{background,foreground}.xml, preview.png
 *
 * 글자는 폰트에서 윤곽선을 뽑아 경로로 저장하므로, 결과물은 폰트 설치 여부와 무관하다.
 */
public class IconGen {
    static final double S = 256; // 기준 좌표계

    // 커피 팔레트
    static final Color CREAM = new Color(0xF6, 0xE7, 0xD2);
    static final Color FOAM = new Color(0xFB, 0xF3, 0xE6);
    static final Color LATTE = new Color(0xDC, 0xB4, 0x86);
    static final Color CARAMEL = new Color(0xC4, 0x8A, 0x52);
    static final Color CREMA = new Color(0xD4, 0x96, 0x58);
    static final Color ESPRESSO = new Color(0x3A, 0x22, 0x14);
    static final Color ESPRESSO_EDGE = new Color(0x24, 0x14, 0x0B);

    /** 칠하기: 단색 또는 두 점 선형 그라데이션, 또는 원형 그라데이션. */
    sealed interface Fill permits Solid, Linear, Radial {}
    record Solid(Color c) implements Fill {}
    record Linear(double x1, double y1, Color c1, double x2, double y2, Color c2) implements Fill {}
    record Radial(double cx, double cy, double r, Color inner, Color outer) implements Fill {}

    /** @param androidBackground 안드로이드 적응형 아이콘의 배경 레이어에 넣을지 */
    record Layer(Shape shape, Fill fill, boolean androidBackground) {}

    record Design(String name, List<Layer> layers, Color androidBgColor) {}

    // ---------- 공통 요소 ----------

    static final double CX = 128, CY = 128;

    static Shape circle(double cx, double cy, double r) {
        return new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r);
    }

    static Shape letters(double cx, double cy, double height) {
        String[] fonts = {"Arial Rounded MT Bold", "Segoe UI Black", Font.SANS_SERIF};
        Font font = null;
        for (String name : fonts) {
            Font f = new Font(name, Font.BOLD, 100);
            if (f.getFamily(Locale.ROOT).equalsIgnoreCase(name) || name.equals(Font.SANS_SERIF)) { font = f; break; }
        }
        FontRenderContext frc = new FontRenderContext(null, true, true);
        GlyphVector gv = font.createGlyphVector(frc, "CB");
        Shape raw = gv.getOutline();
        Rectangle2D b = raw.getBounds2D();
        double k = height / b.getHeight();
        AffineTransform t = new AffineTransform();
        t.translate(cx - b.getWidth() * k / 2, cy - height / 2);
        t.scale(k, k);
        t.translate(-b.getX(), -b.getY());
        return t.createTransformedShape(raw);
    }

    /** 단순한 자: 기준선 하나와 위로 솟은 눈금 넷(양 끝은 길게, 1/3·2/3 지점은 짧게). 작은 크기에서도 뭉개지지 않게 굵게. */
    static Shape ruler(double cx, double top, double width) {
        Area a = new Area();
        double line = 7, w = 7, x0 = cx - width / 2, base = top + 18;
        a.add(new Area(new RoundRectangle2D.Double(x0, base, width, line, line, line)));
        double[][] ticks = {{0, 21}, {1.0 / 3, 15}, {2.0 / 3, 15}, {1, 21}}; // (위치 비율, 기준선 포함 높이)
        for (double[] t : ticks) {
            double x = x0 + (width - w) * t[0];
            a.add(new Area(new RoundRectangle2D.Double(x, base + line - t[1], w, t[1], w, w)));
        }
        return a;
    }

    /** 에스프레소 원 + 크레마 테두리 + 글자 + 자 눈금. */
    static List<Layer> espresso(double cx, double cy, double r) {
        List<Layer> l = new ArrayList<>();
        l.add(new Layer(circle(cx, cy, r), new Linear(cx - r, cy - r, CREMA, cx + r, cy + r, CARAMEL), false));
        double ri = r * 0.86;
        l.add(new Layer(circle(cx, cy, ri), new Radial(cx - ri * 0.25, cy - ri * 0.3, ri * 1.2, ESPRESSO, ESPRESSO_EDGE), false));
        l.add(new Layer(letters(cx, cy - ri * 0.12, ri * 0.62), new Solid(CREAM), false));
        l.add(new Layer(ruler(cx, cy + ri * 0.28, ri * 1.0), new Solid(CREAM), false));
        return l;
    }

    // ---------- 디자인 ----------

    static Design swirl() {
        List<Layer> l = new ArrayList<>();
        Shape plate = new RoundRectangle2D.Double(16, 16, 224, 224, 96, 96);
        l.add(new Layer(plate, new Linear(16, 16, LATTE, 240, 240, CARAMEL), true));
        // 라테 아트 소용돌이: 두 개의 굵은 곡선. 판 밖으로 나가지 않게 판과 교차시킨다.
        Path2D s1 = new Path2D.Double();
        s1.moveTo(10, 70);
        s1.curveTo(80, 20, 150, 40, 170, 90);
        s1.curveTo(190, 140, 240, 150, 262, 120);
        Path2D s2 = new Path2D.Double();
        s2.moveTo(-6, 200);
        s2.curveTo(40, 160, 110, 230, 150, 210);
        s2.curveTo(190, 190, 220, 240, 262, 236);
        for (Path2D p : List.of(s1, s2)) {
            Area a = new Area(new BasicStroke(18, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(p));
            a.intersect(new Area(plate));
            l.add(new Layer(a, new Solid(new Color(FOAM.getRed(), FOAM.getGreen(), FOAM.getBlue(), 150)), true));
        }
        l.addAll(espresso(CX, CY, 84));
        return new Design("swirl", l, LATTE);
    }

    static Design cup() {
        List<Layer> l = new ArrayList<>();
        // 잔과 손잡이를 합친 외곽(cx-r ~ cx+r+46)이 256 안에 들어오게 한다.
        double cx = 108, cy = 128, r = 96;
        // 손잡이: 잔 오른쪽의 둥근 고리
        Area handle = new Area(new RoundRectangle2D.Double(cx + r - 24, cy - 28, 70, 56, 56, 56));
        handle.subtract(new Area(new RoundRectangle2D.Double(cx + r - 4, cy - 12, 34, 24, 24, 24)));
        handle.subtract(new Area(circle(cx, cy, r - 2)));
        l.add(new Layer(handle, new Linear(cx + r, cy - 28, LATTE, cx + r + 46, cy + 28, CARAMEL), false));
        // 잔 테두리(도자기)
        l.add(new Layer(circle(cx, cy, r), new Linear(cx - r, cy - r, FOAM, cx + r, cy + r, LATTE), false));
        l.addAll(espresso(cx, cy, 80));
        return new Design("cup", l, CREAM);
    }

    // ---------- 래스터 ----------

    static Paint paint(Fill f) {
        if (f instanceof Solid s) return s.c();
        if (f instanceof Linear g) return new GradientPaint((float) g.x1(), (float) g.y1(), g.c1(), (float) g.x2(), (float) g.y2(), g.c2());
        Radial r = (Radial) f;
        return new RadialGradientPaint((float) r.cx(), (float) r.cy(), (float) r.r(), new float[]{0f, 1f}, new Color[]{r.inner(), r.outer()});
    }

    static BufferedImage render(Design d, int px) {
        BufferedImage img = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(px / S, px / S);
        for (Layer l : d.layers()) {
            g.setPaint(paint(l.fill()));
            g.fill(l.shape());
        }
        g.dispose();
        return img;
    }

    /** PNG 항목을 담은 ICO (Windows Vista 이상이 읽는 형식). */
    static byte[] ico(List<byte[]> pngs, int[] sizes) {
        int headerSize = 6 + 16 * pngs.size();
        ByteBuffer buf = ByteBuffer.allocate(headerSize + pngs.stream().mapToInt(a -> a.length).sum()).order(ByteOrder.LITTLE_ENDIAN);
        buf.putShort((short) 0).putShort((short) 1).putShort((short) pngs.size());
        int offset = headerSize;
        for (int i = 0; i < pngs.size(); i++) {
            int s = sizes[i];
            buf.put((byte) (s >= 256 ? 0 : s)).put((byte) (s >= 256 ? 0 : s)).put((byte) 0).put((byte) 0);
            buf.putShort((short) 1).putShort((short) 32).putInt(pngs.get(i).length).putInt(offset);
            offset += pngs.get(i).length;
        }
        pngs.forEach(buf::put);
        return buf.array();
    }

    // ---------- 벡터 ----------

    static String pathData(Shape s, AffineTransform t) {
        StringBuilder sb = new StringBuilder();
        PathIterator it = s.getPathIterator(t);
        double[] c = new double[6];
        while (!it.isDone()) {
            switch (it.currentSegment(c)) {
                case PathIterator.SEG_MOVETO -> sb.append("M").append(f(c[0])).append(",").append(f(c[1]));
                case PathIterator.SEG_LINETO -> sb.append("L").append(f(c[0])).append(",").append(f(c[1]));
                case PathIterator.SEG_QUADTO -> sb.append("Q").append(f(c[0])).append(",").append(f(c[1])).append(" ").append(f(c[2])).append(",").append(f(c[3]));
                case PathIterator.SEG_CUBICTO -> sb.append("C").append(f(c[0])).append(",").append(f(c[1])).append(" ").append(f(c[2])).append(",").append(f(c[3])).append(" ").append(f(c[4])).append(",").append(f(c[5]));
                case PathIterator.SEG_CLOSE -> sb.append("Z");
            }
            it.next();
        }
        return sb.toString();
    }

    static String f(double v) {
        String s = String.format(Locale.ROOT, "%.2f", v);
        return s.contains(".") ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
    }

    static String hex(Color c) {
        return c.getAlpha() == 255
            ? String.format("#%02X%02X%02X", c.getRed(), c.getGreen(), c.getBlue())
            : String.format("#%02X%02X%02X%02X", c.getAlpha(), c.getRed(), c.getGreen(), c.getBlue());
    }

    static String svgColor(Color c) { return String.format("#%02X%02X%02X", c.getRed(), c.getGreen(), c.getBlue()); }

    static String svgOpacity(Color c) { return c.getAlpha() == 255 ? "" : " fill-opacity=\"" + f(c.getAlpha() / 255.0) + "\""; }

    static String svg(Design d) {
        StringBuilder defs = new StringBuilder(), body = new StringBuilder();
        int gi = 0;
        for (Layer l : d.layers()) {
            String fill;
            String opacity = "";
            if (l.fill() instanceof Solid s) {
                fill = svgColor(s.c());
                opacity = svgOpacity(s.c());
            } else if (l.fill() instanceof Linear g) {
                defs.append(String.format(Locale.ROOT, "    <linearGradient id=\"g%d\" gradientUnits=\"userSpaceOnUse\" x1=\"%s\" y1=\"%s\" x2=\"%s\" y2=\"%s\"><stop offset=\"0\" stop-color=\"%s\"/><stop offset=\"1\" stop-color=\"%s\"/></linearGradient>\n",
                    gi, f(g.x1()), f(g.y1()), f(g.x2()), f(g.y2()), svgColor(g.c1()), svgColor(g.c2())));
                fill = "url(#g" + gi++ + ")";
            } else {
                Radial r = (Radial) l.fill();
                defs.append(String.format(Locale.ROOT, "    <radialGradient id=\"g%d\" gradientUnits=\"userSpaceOnUse\" cx=\"%s\" cy=\"%s\" r=\"%s\"><stop offset=\"0\" stop-color=\"%s\"/><stop offset=\"1\" stop-color=\"%s\"/></radialGradient>\n",
                    gi, f(r.cx()), f(r.cy()), f(r.r()), svgColor(r.inner()), svgColor(r.outer())));
                fill = "url(#g" + gi++ + ")";
            }
            body.append("  <path fill=\"").append(fill).append("\"").append(opacity).append(" d=\"").append(pathData(l.shape(), null)).append("\"/>\n");
        }
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 256 256\" width=\"256\" height=\"256\">\n  <defs>\n"
            + defs + "  </defs>\n" + body + "</svg>\n";
    }

    static String androidPath(Layer l, AffineTransform t) {
        StringBuilder sb = new StringBuilder();
        String data = pathData(l.shape(), t);
        if (l.fill() instanceof Solid s) {
            return "    <path android:fillColor=\"" + hex(s.c()) + "\" android:pathData=\"" + data + "\"/>\n";
        }
        sb.append("    <path android:pathData=\"").append(data).append("\">\n        <aapt:attr name=\"android:fillColor\">\n");
        if (l.fill() instanceof Linear g) {
            Point2D p1 = t.transform(new Point2D.Double(g.x1(), g.y1()), null), p2 = t.transform(new Point2D.Double(g.x2(), g.y2()), null);
            sb.append(String.format(Locale.ROOT, "            <gradient android:type=\"linear\" android:startX=\"%s\" android:startY=\"%s\" android:endX=\"%s\" android:endY=\"%s\" android:startColor=\"%s\" android:endColor=\"%s\"/>\n",
                f(p1.getX()), f(p1.getY()), f(p2.getX()), f(p2.getY()), hex(g.c1()), hex(g.c2())));
        } else {
            Radial r = (Radial) l.fill();
            Point2D c = t.transform(new Point2D.Double(r.cx(), r.cy()), null);
            sb.append(String.format(Locale.ROOT, "            <gradient android:type=\"radial\" android:centerX=\"%s\" android:centerY=\"%s\" android:gradientRadius=\"%s\" android:startColor=\"%s\" android:endColor=\"%s\"/>\n",
                f(c.getX()), f(c.getY()), f(r.r() * t.getScaleX()), hex(r.inner()), hex(r.outer())));
        }
        sb.append("        </aapt:attr>\n    </path>\n");
        return sb.toString();
    }

    static String androidVector(List<String> paths, Color fullBleed) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<!-- tools/icon/IconGen.java로 생성. 직접 고치지 말 것 -->\n");
        sb.append("<vector xmlns:android=\"http://schemas.android.com/apk/res/android\"\n    xmlns:aapt=\"http://schemas.android.com/aapt\"\n    android:width=\"108dp\" android:height=\"108dp\"\n    android:viewportWidth=\"108\" android:viewportHeight=\"108\">\n");
        if (fullBleed != null) sb.append("    <path android:fillColor=\"").append(hex(fullBleed)).append("\" android:pathData=\"M0,0H108V108H0Z\"/>\n");
        paths.forEach(sb::append);
        sb.append("</vector>\n");
        return sb.toString();
    }

    /**
     * 안드로이드 적응형 아이콘(108dp, 안전 영역 지름 66dp).
     * 배경 레이어: 단색 + 배경 표시가 된 레이어를 108dp 전체로 늘려 깐다.
     * 전경 레이어: 나머지 레이어의 외곽이 안전 영역(64dp 정사각형) 안에 들어오도록 축소해 가운데 둔다.
     */
    static String[] android(Design d) {
        // 배경: 256 기준의 판(16~240)이 108 전체를 덮도록.
        AffineTransform bg = new AffineTransform();
        bg.scale(108 / 224.0, 108 / 224.0);
        bg.translate(-16, -16);
        List<String> bgPaths = new ArrayList<>(), fgPaths = new ArrayList<>();
        Rectangle2D fgBounds = null;
        for (Layer l : d.layers()) {
            if (l.androidBackground()) continue;
            Rectangle2D b = l.shape().getBounds2D();
            fgBounds = fgBounds == null ? b : fgBounds.createUnion(b);
        }
        double target = 64, k = target / Math.max(fgBounds.getWidth(), fgBounds.getHeight());
        AffineTransform fg = new AffineTransform();
        fg.translate(54, 54);
        fg.scale(k, k);
        fg.translate(-fgBounds.getCenterX(), -fgBounds.getCenterY());
        for (Layer l : d.layers()) {
            if (l.androidBackground()) bgPaths.add(androidPath(l, bg));
            else fgPaths.add(androidPath(l, fg));
        }
        return new String[]{androidVector(bgPaths, d.androidBgColor()), androidVector(fgPaths, null)};
    }

    /** 안드로이드 런처처럼 원형으로 잘라 본 모습(확인용). */
    static BufferedImage androidPreview(Design d, int px) {
        BufferedImage img = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setClip(new Ellipse2D.Double(0, 0, px, px));
        double k = px / 108.0;
        g.scale(k, k);
        g.setColor(d.androidBgColor());
        g.fillRect(0, 0, 108, 108);
        // 배경 레이어
        AffineTransform save = g.getTransform();
        g.scale(108 / 224.0, 108 / 224.0);
        g.translate(-16, -16);
        for (Layer l : d.layers()) if (l.androidBackground()) { g.setPaint(paint(l.fill())); g.fill(l.shape()); }
        g.setTransform(save);
        Rectangle2D fb = null;
        for (Layer l : d.layers()) if (!l.androidBackground()) fb = fb == null ? l.shape().getBounds2D() : fb.createUnion(l.shape().getBounds2D());
        double s = 64 / Math.max(fb.getWidth(), fb.getHeight());
        g.translate(54, 54);
        g.scale(s, s);
        g.translate(-fb.getCenterX(), -fb.getCenterY());
        for (Layer l : d.layers()) if (!l.androidBackground()) { g.setPaint(paint(l.fill())); g.fill(l.shape()); }
        g.dispose();
        return img;
    }

    public static void main(String[] args) throws IOException {
        Design d = switch (args.length > 0 ? args[0] : "swirl") {
            case "cup" -> cup();
            default -> swirl();
        };
        File out = new File(args.length > 1 ? args[1] : "build/icon/" + d.name());
        new File(out, "android").mkdirs();

        int[] sizes = {16, 24, 32, 48, 64, 128, 256, 512, 1024};
        int[] icoSizes = {16, 24, 32, 48, 64, 128, 256};
        List<byte[]> icoPngs = new ArrayList<>();
        for (int s : sizes) {
            BufferedImage img = render(d, s);
            ImageIO.write(img, "png", new File(out, "icon-" + s + ".png"));
            for (int is : icoSizes) if (is == s) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                ImageIO.write(img, "png", bo);
                icoPngs.add(bo.toByteArray());
            }
        }
        Files.write(new File(out, "icon.ico").toPath(), ico(icoPngs, icoSizes));
        Files.writeString(new File(out, "icon.svg").toPath(), svg(d), StandardCharsets.UTF_8);
        String[] a = android(d);
        Files.writeString(new File(out, "android/ic_launcher_background.xml").toPath(), a[0], StandardCharsets.UTF_8);
        Files.writeString(new File(out, "android/ic_launcher_foreground.xml").toPath(), a[1], StandardCharsets.UTF_8);

        // 확인용: 여러 크기(밝은/어두운 배경) + 안드로이드 원형 마스크
        int[] show = {256, 128, 64, 48, 32, 16};
        int w = 24 + 128 + 24, h = 2 * (256 + 24) + 24;
        for (int s : show) w += s + 24;
        BufferedImage sheet = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(0xF5F5F5)); g.fillRect(0, 0, w, h / 2);
        g.setColor(new Color(0x2B2B2B)); g.fillRect(0, h / 2, w, h / 2);
        for (int row = 0; row < 2; row++) {
            int x = 24;
            for (int s : show) {
                g.drawImage(render(d, s), x, 24 + row * (256 + 24) + (256 - s), null);
                x += s + 24;
            }
            g.drawImage(androidPreview(d, 128), x, 24 + row * (256 + 24) + 128, null);
        }
        g.dispose();
        ImageIO.write(sheet, "png", new File(out, "preview.png"));
        System.out.println(d.name() + " written to " + out.getAbsolutePath());
    }
}
