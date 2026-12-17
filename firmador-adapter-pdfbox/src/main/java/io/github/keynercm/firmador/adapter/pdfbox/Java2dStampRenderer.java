package io.github.keynercm.firmador.adapter.pdfbox;

import static io.github.keynercm.firmador.adapter.pdfbox.Texts.tr;

import io.github.keynercm.firmador.domain.RenderedStamp;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.StampBox;
import io.github.keynercm.firmador.domain.StampElement;
import io.github.keynercm.firmador.domain.StampRenderer;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.domain.VisibleStamp;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Dibuja plantillas de sello como imagen PNG con Java2D.
 *
 * <p>Usa la fuente Noto Sans incluida en la aplicación (licencia SIL OFL 1.1), para que el sello se
 * vea igual en cualquier sistema operativo. El sello se dibuja a 300 ppp sobre fondo transparente.
 */
public final class Java2dStampRenderer implements StampRenderer {

  /** Resolución de dibujo, en puntos por pulgada. */
  static final int DPI = 300;

  /** Dimensión máxima (en píxeles) de una imagen de la plantilla antes de decodificarla. */
  static final int MAX_IMAGE_DIMENSION = 4096;

  private static final double SCALE = DPI / 72.0;
  private static final double MIN_FONT_SHRINK = 0.6;
  private static final String ELLIPSIS = "…";

  private final Font regular;
  private final Font bold;

  /** Crea el dibujante cargando las fuentes incluidas. */
  public Java2dStampRenderer() {
    this.regular = loadFont("fonts/NotoSans-Regular.ttf");
    this.bold = loadFont("fonts/NotoSans-Bold.ttf");
  }

  @Override
  public RenderedStamp render(VisibleStamp stamp, StampValues values) {
    Objects.requireNonNull(stamp, "stamp");
    Objects.requireNonNull(values, "values");
    StampTemplate template = stamp.template();
    int width = pixels(template.width());
    int height = pixels(template.height());
    BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    Graphics2D graphics = canvas.createGraphics();
    try {
      configure(graphics);
      for (StampElement element : template.elements()) {
        switch (element) {
          case StampElement.Text text -> drawText(graphics, text, values.resolve(text.template()));
          case StampElement.Image image -> drawImage(graphics, image);
          case StampElement.Rule rule -> drawRule(graphics, rule);
        }
      }
    } finally {
      graphics.dispose();
    }
    return new RenderedStamp(
        toPng(canvas), stamp.placement(), stamp.placement().heightFor(template));
  }

  /**
   * Puntos a píxeles; se multiplica antes de dividir para no redondear de más (240 pt = 1000 px).
   */
  static int pixels(double points) {
    // Al menos un píxel: un sello de medidas casi nulas no puede crear una imagen vacía.
    return Math.max(1, (int) Math.ceil(points * DPI / 72.0 - 1e-9));
  }

  private static void configure(Graphics2D graphics) {
    graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    graphics.setRenderingHint(
        RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    graphics.setRenderingHint(
        RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    graphics.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
  }

  private void drawText(Graphics2D graphics, StampElement.Text element, String text) {
    String visible = printable(text);
    if (visible.isEmpty()) {
      return;
    }
    StampBox box = element.box();
    double boxWidth = box.width() * SCALE;
    Font base = (element.bold() ? bold : regular).deriveFont((float) (element.fontSize() * SCALE));
    Font font = shrinkToFit(graphics, base, visible, boxWidth);
    graphics.setFont(font);
    FontMetrics metrics = graphics.getFontMetrics();
    String fitted = truncate(metrics, visible, boxWidth);
    graphics.setColor(Color.decode(element.color()));
    float x = (float) (box.x() * SCALE);
    float baseline = (float) (box.y() * SCALE + metrics.getAscent());
    // Nada se dibuja fuera de la caja del elemento, aunque la fuente sea más alta que ella.
    Shape previous = graphics.getClip();
    graphics.clip(
        new Rectangle2D.Double(
            box.x() * SCALE, box.y() * SCALE, box.width() * SCALE, box.height() * SCALE));
    graphics.drawString(fitted, x, baseline);
    graphics.setClip(previous);
  }

  /**
   * Quita del texto los caracteres de control y de formato, entre ellos los que invierten la
   * dirección del texto (U+202A–U+202E, U+2066–U+2069): con ellos un nombre o un cargo puede
   * aparentar otro en el sello.
   */
  static String printable(String text) {
    StringBuilder builder = new StringBuilder();
    text.codePoints()
        .filter(codePoint -> {
          int type = Character.getType(codePoint);
          return !Character.isISOControl(codePoint)
              && type != Character.FORMAT
              && type != Character.LINE_SEPARATOR
              && type != Character.PARAGRAPH_SEPARATOR;
        })
        .forEach(builder::appendCodePoint);
    return builder.toString().strip();
  }

  private static Font shrinkToFit(Graphics2D graphics, Font font, String text, double maxWidth) {
    double width = graphics.getFontMetrics(font).getStringBounds(text, graphics).getWidth();
    if (width <= maxWidth) {
      return font;
    }
    double factor = Math.max(MIN_FONT_SHRINK, maxWidth / width);
    return font.deriveFont((float) (font.getSize2D() * factor));
  }

  static String truncate(FontMetrics metrics, String text, double maxWidth) {
    if (metrics.stringWidth(text) <= maxWidth) {
      return text;
    }
    // Se recorta por punto de código: cortar entre las dos mitades de un emoji o de un carácter
    // fuera del plano básico dejaría un carácter inválido.
    int end = text.length();
    while (end > 0 && metrics.stringWidth(text.substring(0, end) + ELLIPSIS) > maxWidth) {
      end = text.offsetByCodePoints(end, -1);
    }
    return text.substring(0, end).stripTrailing() + ELLIPSIS;
  }

  private static void drawImage(Graphics2D graphics, StampElement.Image element) {
    BufferedImage image = decode(element.content());
    StampBox box = element.box();
    double boxWidth = box.width() * SCALE;
    double boxHeight = box.height() * SCALE;
    double scale = Math.min(boxWidth / image.getWidth(), boxHeight / image.getHeight());
    double drawnWidth = image.getWidth() * scale;
    double drawnHeight = image.getHeight() * scale;
    double x = box.x() * SCALE + (boxWidth - drawnWidth) / 2;
    double y = box.y() * SCALE + (boxHeight - drawnHeight) / 2;
    AffineTransform transform = new AffineTransform(scale, 0, 0, scale, x, y);
    graphics.drawImage(image, transform, null);
  }

  private static void drawRule(Graphics2D graphics, StampElement.Rule element) {
    StampBox box = element.box();
    graphics.setColor(Color.decode(element.color()));
    graphics.fill(
        new Rectangle2D.Double(
            box.x() * SCALE, box.y() * SCALE, box.width() * SCALE, box.height() * SCALE));
  }

  /**
   * Decodifica una imagen después de comprobar sus dimensiones, para no reservar memoria de más con
   * imágenes manipuladas (bombas de descompresión).
   */
  static BufferedImage decode(byte[] content) {
    try (ImageInputStream input =
        ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
      Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
      if (!readers.hasNext()) {
        throw new SigningException(tr("La imagen del sello no tiene un formato reconocido."));
      }
      ImageReader reader = readers.next();
      try {
        // Solo PNG y JPEG, los que admite la plantilla: otros lectores de ImageIO (BMP, GIF, TIFF)
        // no se usan con imágenes que vienen de fuera.
        List<String> formats =
            reader.getOriginatingProvider() == null
                ? List.of()
                : List.of(reader.getOriginatingProvider().getFormatNames());
        if (!formats.contains("png") && !formats.contains("jpeg")) {
          throw new SigningException(tr("La imagen del sello no tiene un formato reconocido."));
        }
        reader.setInput(input, true, true);
        int width = reader.getWidth(0);
        int height = reader.getHeight(0);
        if (width <= 0 || height <= 0) {
          throw new SigningException(tr("No se pudo leer la imagen del sello."));
        }
        if (width > MAX_IMAGE_DIMENSION || height > MAX_IMAGE_DIMENSION) {
          throw new SigningException(
              tr(
                  "La imagen del sello es demasiado grande (%d×%d px; máximo %d px por lado).",
                  width, height, MAX_IMAGE_DIMENSION));
        }
        BufferedImage image = reader.read(0);
        if (image == null) {
          throw new IOException("No image in the stamp file");
        }
        return image;
      } finally {
        reader.dispose();
      }
    } catch (IOException | RuntimeException e) {
      if (e instanceof SigningException signing) {
        throw signing;
      }
      // ImageIO lanza excepciones de ejecución ante imágenes dañadas (perfiles de color, rásteres).
      throw new SigningException(tr("No se pudo leer la imagen del sello."), e);
    }
  }

  private static byte[] toPng(BufferedImage image) {
    try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      if (!ImageIO.write(image, "png", out)) {
        throw new IllegalStateException("No hay un codificador PNG disponible");
      }
      return out.toByteArray();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static Font loadFont(String resource) {
    try (InputStream in = Java2dStampRenderer.class.getResourceAsStream(resource)) {
      if (in == null) {
        throw new IllegalStateException("Falta la fuente incluida: " + resource);
      }
      return Font.createFont(Font.TRUETYPE_FONT, in);
    } catch (IOException | FontFormatException e) {
      throw new IllegalStateException("No se pudo cargar la fuente: " + resource, e);
    }
  }
}
