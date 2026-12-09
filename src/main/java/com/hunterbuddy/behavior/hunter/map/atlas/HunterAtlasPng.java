package com.hunterbuddy.behavior.hunter.map.atlas;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import javax.imageio.ImageIO;

public final class HunterAtlasPng {
    private HunterAtlasPng() {}

    public static void write(HunterAtlasRaster raster, Path target) throws IOException {
        Path file = target.toAbsolutePath();
        BufferedImage image = new BufferedImage(raster.width(), raster.height(), BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, raster.width(), raster.height(), raster.pixels(), 0, raster.width());
        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        if (!ImageIO.write(image, "png", temporary.toFile())) throw new IOException("no PNG writer available");
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
