package io.github.keynercm.firmador.ui;

import java.io.IOException;

/** Ajustes del usuario: los vigentes y su guardado. */
public interface SettingsStore {

  /**
   * Ajustes vigentes. Si el archivo no existe o un valor está dañado, se usan los de fábrica.
   *
   * @return los ajustes
   */
  Settings current();

  /**
   * Guarda los ajustes y los aplica desde la próxima firma, sin reiniciar.
   *
   * @param settings ajustes nuevos
   * @throws IOException si no se pueden guardar; en ese caso siguen los anteriores
   */
  void save(Settings settings) throws IOException;
}
