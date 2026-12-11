import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Dibuja el ícono de Firmador Digital (el mismo logo del encabezado de la ventana: cuadro con
 * degradado azul a verde y una pluma blanca) y lo guarda en los formatos de cada sistema.
 *
 * <p>Uso, desde la raíz del repositorio: {@code java tools/icon/GenerateIcons.java}
 */
public final class GenerateIcons {

  private static final Path PACKAGING = Path.of("firmador-app", "src", "packaging");
  private static final Path UI_ICONS =
      Path.of("firmador-ui", "src", "main", "resources", "io", "github", "keynercm", "firmador", "ui");

  public static void main(String[] args) throws IOException {
    Files.createDirectories(PACKAGING.resolve("windows"));
    Files.createDirectories(PACKAGING.resolve("linux"));
    Files.createDirectories(PACKAGING.resolve("macos"));
    Files.createDirectories(UI_ICONS);

    Files.write(PACKAGING.resolve("windows").resolve("Firmador.ico"), ico(16, 24, 32, 48, 64, 128, 256));
    ImageIO.write(draw(512), "png", PACKAGING.resolve("linux").resolve("Firmador.png").toFile());
    Files.write(PACKAGING.resolve("macos").resolve("Firmador.icns"), icns());
    for (int size : new int[] {16, 32, 64, 256}) {
      ImageIO.write(draw(size), "png", UI_ICONS.resolve("icono-" + size + ".png").toFile());
    }
  }

  /** Logo en una grilla de 24 × 24 escalada al tamaño pedido. */
  static BufferedImage draw(int size) {
    BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    double margin = size * 0.04;
    double box = size - 2 * margin;
    g.setPaint(
        new GradientPaint(
            (float) margin, (float) margin, new Color(0x3B82F6),
            (float) (margin + box), (float) (margin + box), new Color(0x10B981)));
    g.fill(new RoundRectangle2D.Double(margin, margin, box, box, box * 0.45, box * 0.45));

    // Pluma: "M4 20h16 M7 16l9-9 3 3-9 9H7z", centrada según su contorno (x 4–20, y 7–20).
    Path2D pen = new Path2D.Double();
    pen.moveTo(4, 20);
    pen.lineTo(20, 20);
    pen.moveTo(7, 16);
    pen.lineTo(16, 7);
    pen.lineTo(19, 10);
    pen.lineTo(10, 19);
    pen.lineTo(7, 19);
    pen.closePath();
    double scale = box * 0.62 / 16.0;
    AffineTransform transform = new AffineTransform();
    transform.translate(margin + box / 2, margin + box / 2);
    transform.scale(scale, scale);
    transform.translate(-12, -13.5);
    g.setColor(Color.WHITE);
    g.setStroke(
        new BasicStroke(
            (float) Math.max(1.2, 1.9 * scale), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(transform.createTransformedShape(pen));
    g.dispose();
    return image;
  }

  static byte[] png(int size) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(draw(size), "png", out);
    return out.toByteArray();
  }

  /** ICO con una imagen PNG por tamaño (formato admitido desde Windows Vista). */
  static byte[] ico(int... sizes) throws IOException {
    List<byte[]> images = new ArrayList<>();
    for (int size : sizes) {
      images.add(png(size));
    }
    int offset = 6 + 16 * sizes.length;
    ByteBuffer buffer =
        ByteBuffer.allocate(offset + images.stream().mapToInt(i -> i.length).sum())
            .order(ByteOrder.LITTLE_ENDIAN);
    buffer.putShort((short) 0).putShort((short) 1).putShort((short) sizes.length);
    for (int i = 0; i < sizes.length; i++) {
      int size = sizes[i];
      buffer.put((byte) (size >= 256 ? 0 : size)).put((byte) (size >= 256 ? 0 : size));
      buffer.put((byte) 0).put((byte) 0).putShort((short) 1).putShort((short) 32);
      buffer.putInt(images.get(i).length).putInt(offset);
      offset += images.get(i).length;
    }
    images.forEach(buffer::put);
    return buffer.array();
  }

  /** ICNS con imágenes PNG de 256, 512 y 1024 px (tipos ic08, ic09 e ic10). */
  static byte[] icns() throws IOException {
    String[] types = {"ic08", "ic09", "ic10"};
    int[] sizes = {256, 512, 1024};
    ByteArrayOutputStream entries = new ByteArrayOutputStream();
    DataOutputStream data = new DataOutputStream(entries);
    for (int i = 0; i < types.length; i++) {
      byte[] image = png(sizes[i]);
      data.writeBytes(types[i]);
      data.writeInt(8 + image.length);
      data.write(image);
    }
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    DataOutputStream file = new DataOutputStream(out);
    file.writeBytes("icns");
    file.writeInt(8 + entries.size());
    file.write(entries.toByteArray());
    return out.toByteArray();
  }
}
