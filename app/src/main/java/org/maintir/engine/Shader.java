package org.maintir.engine;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.maintir.android.Assets;

import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.lwjgl.opengl.GL20.*;

public class Shader {
    private final int programId;
    private final FloatBuffer matBuffer = BufferUtils.createFloatBuffer(16);

    // Конструктор 1: Для чтения шейдеров из ФАЙЛОВ в resources
    public Shader(String vertPath, String fragPath) {
        this(loadSource(vertPath), loadSource(fragPath), true);
    }

    // Конструктор 2: Для шейдеров, переданных прямо СТРОКАМИ (используется в LoadingScreen)
    public Shader(String vertSource, String fragSource, boolean isSourceCode) {
        int vert = compileShader(vertSource, GL_VERTEX_SHADER);
        int frag = compileShader(fragSource, GL_FRAGMENT_SHADER);

        programId = glCreateProgram();
        glAttachShader(programId, vert);
        glAttachShader(programId, frag);
        glLinkProgram(programId);

        glDeleteShader(vert);
        glDeleteShader(frag);
    }

    private static String loadSource(String path) {
        try (InputStream in = Assets.open(path)) {
            if (in == null) throw new RuntimeException("Не найден файл шейдера: " + path);
            return new String(Assets.readAll(in), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new RuntimeException("Ошибка чтения шейдера: " + path, e);
        }
    }

    private static final Pattern VERSION_LINE =
            Pattern.compile("#version\\s+[0-9]+\\s*(core|es)?");

    /**
     * Переводит десктопный GLSL 3.30 в GLSL ES 3.00, который понимает Android.
     * Различия: версия, обязательный precision (в том числе для sampler2DArray —
     * у него в ES 3.00 нет точности по умолчанию, и Mali/Adreno на этом падают),
     * плюс чистка не-ASCII символов (кириллица в комментариях ломает некоторые драйверы).
     */
    public static String toGles(String code) {
        String s = code;

        // Некоторые драйверы (и glslang) требуют, чтобы #version был самым первым
        // символом шейдера — никаких пустых строк и отступов перед ним.
        s = s.replaceAll("^\\s+", "");

        // В комментариях шейдеров есть кириллица; GLSL ES допускает только ASCII.
        s = s.replaceAll("[^\\x00-\\x7F]", "");

        Matcher m = VERSION_LINE.matcher(s);
        if (m.find()) {
            s = m.replaceFirst("#version 300 es");
        } else {
            s = "#version 300 es\n" + s;
        }

        // Совместимость со старыми именами функций.
        s = s.replace("texture2D(", "texture(");

        int lineEnd = s.indexOf('\n');
        if (lineEnd < 0) lineEnd = s.length() - 1;
        String header = s.substring(0, lineEnd + 1);
        String body = s.substring(Math.min(lineEnd + 1, s.length()));

        // В GLSL ES точность во фрагментном шейдере обязательна.
        if (!body.contains("precision highp float")) {
            body = "precision highp float;\n"
                    + "precision highp int;\n"
                    + "precision highp sampler2D;\n"
                    + "precision highp sampler2DArray;\n"
                    + "precision highp sampler3D;\n"
                    + "precision highp samplerCube;\n"
                    + body;
        }
        return header + body;
    }

    private int compileShader(String code, int type) {
        int id = glCreateShader(type);
        glShaderSource(id, toGles(code));
        glCompileShader(id);
        if (glGetShaderi(id, GL_COMPILE_STATUS) == 0) {
            throw new RuntimeException("Ошибка компиляции шейдера: " + glGetShaderInfoLog(id));
        }
        return id;
    }

    public void use() {
        glUseProgram(programId);
    }

    public void setUniform(String name, Matrix4f matrix) {
        matBuffer.clear();
        matrix.get(matBuffer);
        glUniformMatrix4fv(glGetUniformLocation(programId, name), false, matBuffer);
    }

    public void setUniform(String name, Vector3f vector) {
        glUniform3f(glGetUniformLocation(programId, name), vector.x, vector.y, vector.z);
    }

    public void setUniform(String name, float value) {
        glUniform1f(glGetUniformLocation(programId, name), value);
    }

    public void setUniform(String name, int value) {
        glUniform1i(glGetUniformLocation(programId, name), value);
    }

    public void setUniform(String name, float v0, float v1) {
        glUniform2f(glGetUniformLocation(programId, name), v0, v1);
    }

    public void setUniform(String name, float v0, float v1, float v2) {
        glUniform3f(glGetUniformLocation(programId, name), v0, v1, v2);
    }

    public void setUniform(String name, float v0, float v1, float v2, float v3) {
        glUniform4f(glGetUniformLocation(programId, name), v0, v1, v2, v3);
    }

    public void cleanup() {
        glDeleteProgram(programId);
    }
}