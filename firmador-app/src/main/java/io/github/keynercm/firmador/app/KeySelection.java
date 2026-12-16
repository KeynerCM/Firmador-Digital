package io.github.keynercm.firmador.app;

import static io.github.keynercm.firmador.app.Texts.tr;

import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.SigningKey;
import java.util.List;

/** Elección del certificado de firma en la línea de comandos. */
final class KeySelection {

  private KeySelection() {}

  /**
   * Elige la llave con la que se firma.
   *
   * @param keys llaves de firma vigentes
   * @param certificateId id (o inicio del id) indicado con {@code --certificado}; puede ser nulo
   * @return la llave elegida
   * @throws SigningException si no hay llaves, el id es ambiguo o hay varias y no se indicó cuál
   */
  static SigningKey choose(List<SigningKey> keys, String certificateId) {
    if (keys.isEmpty()) {
      throw new SigningException(
          tr(
              "No se encontraron certificados de firma vigentes. Verifique que la tarjeta esté"
                  + " insertada."));
    }
    if (certificateId != null) {
      List<SigningKey> matches =
          keys.stream().filter(key -> key.id().startsWith(certificateId)).toList();
      if (matches.size() != 1) {
        throw new SigningException(
            tr("El id '%s' coincide con %d certificados.", certificateId, matches.size()));
      }
      return matches.getFirst();
    }
    if (keys.size() > 1) {
      throw new SigningException(
          tr(
              "Hay %d certificados de firma. Indique cuál usar con --certificado (vea el comando"
                  + " 'certificados').",
              keys.size()));
    }
    return keys.getFirst();
  }
}
