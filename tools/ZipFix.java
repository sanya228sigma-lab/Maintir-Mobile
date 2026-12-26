import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Enumeration;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Чинит APK после aapt2 под Windows:
 *  - заменяет обратные слэши в именах файлов на прямые
 *    (aapt2 -A пишет "assets/shaders\block.vert", а AssetManager ищет "assets/shaders/block.vert");
 *  - оставляет resources.arsc без сжатия (требование Android 11+ для targetSdk >= 30).
 *
 * Использование: java ZipFix <apk> <apk.tmp>
 */
public final class ZipFix {

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("Использование: java ZipFix <apk> <out>");
            System.exit(2);
        }
        Path in = Paths.get(args[0]);
        Path out = Paths.get(args[1]);

        try (ZipFile zf = new ZipFile(in.toFile());
             ZipOutputStream zos = new ZipOutputStream(
                     new BufferedOutputStream(Files.newOutputStream(out)))) {

            Enumeration<? extends ZipEntry> entries = zf.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                String name = e.getName().replace('\\', '/');
                if (name.endsWith("/") || name.isEmpty()) continue;

                byte[] data = readAll(zf.getInputStream(e));
                ZipEntry ne = new ZipEntry(name);
                if (e.getTime() > 0) ne.setTime(e.getTime());

                if (name.equals("resources.arsc")) {
                    CRC32 crc = new CRC32();
                    crc.update(data);
                    ne.setMethod(ZipEntry.STORED);
                    ne.setSize(data.length);
                    ne.setCompressedSize(data.length);
                    ne.setCrc(crc.getValue());
                }

                zos.putNextEntry(ne);
                zos.write(data);
                zos.closeEntry();
            }
        }

        Files.delete(in);
        Files.move(out, in);
        System.out.println("ZipFix: " + in.getFileName() + " — имена и resources.arsc в порядке");
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 16);
        byte[] buf = new byte[1 << 16];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toByteArray();
    }
}
