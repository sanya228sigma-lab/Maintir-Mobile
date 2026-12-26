import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Rectangle2D;
import java.io.File;

/**
 * Проверка, влезает ли атлас шрифта 2048x2048 при запекании 32..0x45F
 * тем же алгоритмом полок, что и в STBTruetype (Android-шим).
 */
public final class AtlasCheck {
    public static void main(String[] args) throws Exception {
        String path = args.length > 0 ? args[0] : "app/src/main/assets/fonts/arial.ttf";
        float px = args.length > 1 ? Float.parseFloat(args[1]) : 64f;
        int pw = 2048, ph = 2048;

        Font base = Font.createFont(Font.TRUETYPE_FONT, new File(path));
        Font font = base.deriveFont(px);
        FontRenderContext frc = new FontRenderContext(null, true, true);

        int shelfX = 1, shelfY = 1, shelfH = 0;
        int baked = 0, overflow = 0, empty = 0;
        int maxW = 0, maxH = 0;

        for (int c = 32; c < 0x460; c++) {
            String s = String.valueOf((char) c);
            GlyphVector gv = font.createGlyphVector(frc, s);
            Rectangle2D r = gv.getPixelBounds(frc, 0, 0);
            int gw = (int) Math.ceil(r.getWidth());
            int gh = (int) Math.ceil(r.getHeight());
            if (gw <= 0 || gh <= 0) { empty++; continue; }

            int cellW = gw + 2, cellH = gh + 2;
            maxW = Math.max(maxW, cellW);
            maxH = Math.max(maxH, cellH);

            if (shelfX + cellW >= pw) {
                shelfX = 1;
                shelfY += shelfH + 1;
                shelfH = 0;
            }
            if (shelfY + cellH >= ph) {
                overflow++;
                continue;
            }
            shelfX += cellW + 1;
            shelfH = Math.max(shelfH, cellH);
            baked++;
        }

        System.out.println("px=" + px + " baked=" + baked + " empty=" + empty
                + " overflow=" + overflow);
        System.out.println("used height=" + (shelfY + shelfH) + " of " + ph
                + ", maxCell=" + maxW + "x" + maxH);
        System.out.println(overflow == 0 ? "РЕЗУЛЬТАТ: влезает" : "РЕЗУЛЬТАТ: НЕ ВЛЕЗАЕТ");
    }
}
