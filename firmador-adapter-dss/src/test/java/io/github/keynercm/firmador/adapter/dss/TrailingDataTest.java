package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class TrailingDataTest {

  private static boolean present(String content) {
    return TrailingData.present(content.getBytes(StandardCharsets.ISO_8859_1));
  }

  /** Agrega una tabla de referencias, su tráiler y el cierre con el desplazamiento correcto. */
  private static String revision(String before) {
    return before
        + "xref\n0 1\n0000000000 65535 f \ntrailer\n<< >>\nstartxref\n"
        + before.length()
        + "\n%%EOF";
  }

  @Test
  void aFileThatEndsAtItsLastRevisionHasNoTrailingData() {
    String pdf = revision("%PDF-1.7\n1 0 obj\n<< >>\nendobj\n");

    assertThat(present(pdf)).isFalse();
    assertThat(present(pdf + "\r\n")).isFalse();
    assertThat(present(pdf + "\n \t\f\0")).isFalse();
  }

  /** Agrega una revisión que registra en su tabla el objeto 2 escrito en ella. */
  private static String update(String before, String extra) {
    String body = before + "\n" + extra;
    int object = body.length();
    body += "2 0 obj\n<< >>\nendobj\n";
    return body
        + "xref\n2 1\n"
        + String.format("%010d", object)
        + " 00000 n \n"
        + "trailer\n<< >>\nstartxref\n"
        + body.length()
        + "\n%%EOF";
  }

  @Test
  void anIncrementalUpdateThatEndsInItsOwnRevisionHasNoTrailingData() {
    String first = revision("%PDF-1.7\n1 0 obj\n<< >>\nendobj\n");

    assertThat(present(update(first, ""))).isFalse();
  }

  @Test
  void closingAppendedObjectsWithTheStartxrefOfAnOlderRevisionDoesNotHideThem() {
    // Auditoría v2 (V2-A3): el último startxref apuntaba a la tabla de la revisión original.
    String body = "%PDF-1.7\n1 0 obj\n<< >>\nendobj\n";
    String pdf = revision(body);

    assertThat(
            present(
                pdf
                    + "\n4 0 obj\n<< /Evil true >>\nendobj\nstartxref\n"
                    + body.length()
                    + "\n%%EOF\n"))
        .isTrue();
  }

  @Test
  void aStartxrefToAnObjectThatIsNotAReferenceStreamIsSuspicious() {
    String pdf = revision("%PDF-1.7\n");
    int evil = pdf.length() + 1;

    assertThat(
            present(pdf + "\n99 0 obj\n<< /Evil true >>\nendobj\nstartxref\n" + evil + "\n%%EOF\n"))
        .isTrue();
  }

  @Test
  void objectsAnUpdateDoesNotListAreTrailingData() {
    String first = revision("%PDF-1.7\n1 0 obj\n<< >>\nendobj\n");

    assertThat(present(update(first, "7 0 obj\n<< /Evil true >>\nendobj\n"))).isTrue();
    assertThat(present(update(first, "% comentario\n"))).isFalse();
  }

  @Test
  void aLinearizedFileEndsWithAStartxrefToItsFirstPageTable() {
    String head = "%PDF-1.7\n1 0 obj\n<< /Linearized 1 >>\nendobj\n";
    String firstPage =
        head + "xref\n0 1\n0000000000 65535 f \ntrailer\n<< >>\nstartxref\n0\n%%EOF\n";
    String pdf =
        firstPage
            + "2 0 obj\n<< >>\nendobj\nxref\n0 1\n0000000000 65535 f \ntrailer\n<< >>\n"
            + "startxref\n"
            + head.length()
            + "\n%%EOF\n";

    assertThat(present(pdf)).isFalse();
  }

  @Test
  void aCrossReferenceStreamIsAlsoAValidEnd() {
    String body = "%PDF-1.7\n";
    String pdf =
        body
            + "5 0 obj\n<< /Type /XRef >>\nstream\nendstream\nendobj\nstartxref\n"
            + body.length()
            + "\n%%EOF\n";

    assertThat(present(pdf)).isFalse();
  }

  @Test
  void objectsAppendedAfterTheLastEofAreTrailingData() {
    String pdf = revision("%PDF-1.7\n");

    assertThat(present(pdf + "\n4 0 obj\n<< >>\nendobj\n")).isTrue();
    assertThat(present(pdf + "x")).isTrue();
  }

  @Test
  void closingTheAppendedObjectsWithAnotherEofDoesNotHideThem() {
    // SEC-A3: antes bastaba con terminar lo agregado en %%EOF.
    String pdf = revision("%PDF-1.7\n");

    assertThat(present(pdf + "\n4 0 obj\n<< /Evil true >>\nendobj\n%%EOF\n")).isTrue();
  }

  @Test
  void aStartxrefThatPointsNowhereIsSuspicious() {
    assertThat(present("%PDF-1.7\nstartxref\n999999\n%%EOF")).isTrue();
    assertThat(present("%PDF-1.7\nbasura\nstartxref\n9\n%%EOF")).isTrue();
    assertThat(present("%PDF-1.7\nstartxref\n\n%%EOF")).isTrue();
  }

  @Test
  void aFileWithoutStartxrefIsSuspicious() {
    assertThat(present("%PDF-1.7\n1 0 obj")).isTrue();
    assertThat(present("")).isTrue();
  }
}
