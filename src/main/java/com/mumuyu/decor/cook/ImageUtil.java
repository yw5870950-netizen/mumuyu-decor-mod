package com.mumuyu.decor.cook;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Base64;

public final class ImageUtil {
    private ImageUtil() {}

    /** 拷贝或转换（JPG→PNG）到目标目录。返回是否成功。 */
    public static boolean normalize(Path src, Path dst) {
        try {
            Files.createDirectories(dst.getParent());
            String n = src.getFileName().toString().toLowerCase();
            if (n.endsWith(".png")) {
                Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
                return true;
            }
            if (n.endsWith(".jpg") || n.endsWith(".jpeg")) {
                BufferedImage img = ImageIO.read(src.toFile());
                if (img == null) return false;
                BufferedImage out = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
                out.getGraphics().drawImage(img, 0, 0, null);
                ImageIO.write(out, "png", dst.toFile());
                return true;
            }
            return false;
        } catch (Exception e) { return false; }
    }

    public static boolean writeBase64Png(String b64, Path dst) {
        try {
            Files.createDirectories(dst.getParent());
            String data = b64;
            if (data.startsWith("data:")) data = data.substring(data.indexOf(',') + 1);
            byte[] bytes = Base64.getDecoder().decode(data);
            Files.write(dst, bytes);
            return true;
        } catch (Exception e) { return false; }
    }

    public static int[] size(Path p) {
        try (java.io.InputStream in = Files.newInputStream(p)) {
            BufferedImage img = ImageIO.read(in);
            if (img == null) return new int[]{ 0, 0 };
            return new int[]{ img.getWidth(), img.getHeight() };
        } catch (Exception e) { return new int[]{ 0, 0 }; }
    }
}
