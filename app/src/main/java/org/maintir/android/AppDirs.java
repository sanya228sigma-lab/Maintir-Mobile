package org.maintir.android;

import java.io.File;
import java.nio.file.Path;

/** Рабочие папки игры на Android (вместо текущего каталога процесса). */
public final class AppDirs {

    private AppDirs() {}

    public static Path root() {
        File dir = AndroidBridge.getFilesDir();
        if (dir == null) dir = new File(".");
        return dir.toPath();
    }

    public static Path resolve(String name) {
        return root().resolve(name);
    }
}
