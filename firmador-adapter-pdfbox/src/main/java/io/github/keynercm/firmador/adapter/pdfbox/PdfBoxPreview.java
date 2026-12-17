package io.github.keynercm.firmador.adapter.pdfbox;

import static io.github.keynercm.firmador.adapter.pdfbox.Texts.tr;

import io.github.keynercm.firmador.domain.PageImage;
import io.github.keynercm.firmador.domain.PageSize;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.PdfPreview;
import io.github.keynercm.firmador.domain.SigningException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.io.RandomAccessStreamCache.StreamCacheCreateFunction;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

/**
 * Vista previa de PDF con Apache PDFBox.
 *
 * <p>Los documentos vienen de fuera y pueden ser hostiles: el contenido se guarda en archivos
 * temporales en lugar de memoria, la escala está acotada y se limita el tamaño de la imagen
 * resultante.
 */
public final class PdfBoxPreview implements PdfPreview {

  /**
   * Píxeles máximos de una página dibujada (unos 32 megapíxeles, 128 MiB de imagen): alcanza para
   * una hoja A2 a la escala máxima y deja memoria de sobra en un equipo de 4 GB.
   */
  static final long MAX_PIXELS = 32L * 1024 * 1024;

  /** Páginas que se aceptan como máximo. */
  static final int MAX_PAGES = 10_000;

  private static final StreamCacheCreateFunction TEMP_FILE_CACHE =
      IOUtils.createTempFileOnlyStreamCache();

  /** Crea la vista previa. */
  public PdfBoxPreview() {
    // Sin estado: cada llamada abre el documento y lo cierra al terminar.
  }

  @Override
  public List<PageSize> pageSizes(PdfDocument document) {
    Objects.requireNonNull(document, "document");
    try (PDDocument pdf = open(document)) {
      // El tamaño inicial no sale de /Count: un PDF de pocos bytes puede declarar 500 millones de
      // páginas y agotar la memoria al reservar la lista.
      List<PageSize> sizes = new ArrayList<>();
      for (PDPage page : pdf.getPages()) {
        if (sizes.size() >= MAX_PAGES) {
          throw new SigningException(
              tr("El documento tiene más de %d páginas, el máximo que se admite.", MAX_PAGES));
        }
        sizes.add(visibleSize(page, sizes.size() + 1));
      }
      return List.copyOf(sizes);
    } catch (SigningException e) {
      throw e;
    } catch (IOException | RuntimeException e) {
      // PDFBox lanza excepciones de ejecución ante estructuras dañadas (por ejemplo, un árbol de
      // páginas que declara más páginas de las que tiene); se contienen aquí con un mensaje.
      throw new SigningException(tr("No se pudo leer el documento PDF."), e);
    }
  }

  @Override
  public PageImage renderPage(PdfDocument document, int page, double scale) {
    Objects.requireNonNull(document, "document");
    if (!(scale > 0 && scale <= MAX_SCALE)) {
      throw new IllegalArgumentException(tr("La escala debe estar entre 0 y %s", MAX_SCALE));
    }
    try (PDDocument pdf = open(document)) {
      if (page < 1 || page > pdf.getNumberOfPages()) {
        throw new SigningException(
            tr("La página %d no existe; el documento tiene %d.", page, pdf.getNumberOfPages()));
      }
      PageSize size = visibleSize(pdf.getPage(page - 1), page);
      if (pixels(size, scale) > MAX_PIXELS) {
        throw new SigningException(
            tr("La página es demasiado grande para mostrarla a esta escala."));
      }
      PDFRenderer renderer = new PDFRenderer(pdf);
      // Las imágenes del PDF se reducen al leerlas si la página se dibuja más chica que ellas: un
      // escaneo de 10 000 × 10 000 px no se descomprime entero para una miniatura.
      renderer.setSubsamplingAllowed(true);
      BufferedImage image = renderer.renderImage(page - 1, (float) scale, ImageType.RGB);
      return new PageImage(toPng(image), image.getWidth(), image.getHeight());
    } catch (SigningException e) {
      throw e;
    } catch (IOException | RuntimeException e) {
      // PDFBox lanza excepciones de ejecución ante estructuras dañadas (por ejemplo, un árbol de
      // páginas que declara más páginas de las que tiene); se contienen aquí con un mensaje.
      throw new SigningException(tr("No se pudo dibujar la página %d.", page), e);
    }
  }

  private static PDDocument open(PdfDocument document) throws IOException {
    try {
      return Loader.loadPDF(document.content(), "", null, null, TEMP_FILE_CACHE);
    } catch (InvalidPasswordException e) {
      throw new SigningException(
          tr("El documento está protegido con contraseña. Quite la protección antes de firmarlo."),
          e);
    }
  }

  /**
   * Píxeles de la imagen que PDFBox reservaría para la página: cada lado se redondea hacia arriba y
   * tiene al menos un píxel. Multiplicar los puntos no basta: una página de 10⁵⁷ por 0,01 puntos da
   * un producto pequeño, pero una imagen de miles de millones de píxeles de ancho por uno de alto
   * (hallazgo del fuzzing, docs/fuzzing.md).
   */
  static double pixels(PageSize size, double scale) {
    double width = Math.max(1, Math.ceil(size.width() * scale));
    double height = Math.max(1, Math.ceil(size.height() * scale));
    return width * height;
  }

  /**
   * Tamaño visible de la página. Un PDF dañado o manipulado puede declarar un recuadro sin
   * superficie (ancho o alto cero) o con números que no son finitos; ese documento se rechaza con
   * un mensaje en vez de dejar pasar un tamaño inválido (hallazgo del fuzzing, docs/fuzzing.md).
   */
  private static PageSize visibleSize(PDPage page, int number) {
    PDRectangle box = page.getCropBox();
    double width = box.getWidth();
    double height = box.getHeight();
    if (!(width > 0 && height > 0 && Double.isFinite(width) && Double.isFinite(height))) {
      throw new SigningException(
          tr("La página %d del documento no tiene un tamaño válido: el PDF está dañado.", number));
    }
    boolean rotated = page.getRotation() % 180 != 0;
    return rotated ? new PageSize(height, width) : new PageSize(width, height);
  }

  private static byte[] toPng(BufferedImage image) throws IOException {
    try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      if (!ImageIO.write(image, "png", out)) {
        throw new IOException("No PNG writer for the page image");
      }
      return out.toByteArray();
    }
  }
}
