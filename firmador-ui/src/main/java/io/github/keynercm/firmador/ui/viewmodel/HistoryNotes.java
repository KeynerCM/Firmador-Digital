package io.github.keynercm.firmador.ui.viewmodel;

import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SigningKey;
import io.github.keynercm.firmador.domain.SigningRecord;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.ui.UiServices;
import java.io.IOException;
import java.nio.file.Path;

/** Anota en el historial cada documento firmado y guardado, si el usuario lo tiene activado. */
final class HistoryNotes {

  private HistoryNotes() {}

  /**
   * Anota una firma. El historial es una ayuda: si no se puede anotar, el firmado igual quedó
   * guardado y la firma no falla.
   *
   * @param services servicios de la interfaz
   * @param original documento original
   * @param target dónde se guardó el firmado
   * @param signed el documento firmado
   * @param key llave con la que se firmó
   * @return {@code false} si el historial está activado pero no se pudo anotar
   */
  static boolean note(
      UiServices services, Path original, Path target, PdfDocument signed, SigningKey key) {
    if (!services.settings().current().keepHistory()) {
      return true;
    }
    try {
      services
          .history()
          .add(
              new SigningRecord(
                  services.clock().instant(),
                  String.valueOf(original.getFileName()),
                  String.valueOf(original.toAbsolutePath()),
                  String.valueOf(target.toAbsolutePath()),
                  signed.sha256(),
                  StampValues.displayName(key.subjectName())));
      return true;
    } catch (IOException | IllegalArgumentException e) {
      return false;
    }
  }
}
