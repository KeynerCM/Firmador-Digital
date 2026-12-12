package io.github.keynercm.firmador.domain;

import java.io.IOException;
import java.util.List;

/** Historial local de las firmas hechas con el programa (RF-11). */
public interface SigningHistory {

  /** Registros que se conservan como máximo; al pasarse, se descartan los más antiguos. */
  int MAX_ENTRIES = 1000;

  /**
   * Registros, del más reciente al más antiguo. Los dañados se omiten.
   *
   * @return los registros
   * @throws IOException si no se puede leer el historial
   */
  List<SigningRecord> entries() throws IOException;

  /**
   * Agrega una firma al principio del historial.
   *
   * @param record la firma
   * @throws IOException si no se puede guardar
   */
  void add(SigningRecord record) throws IOException;

  /**
   * Quita un registro; si no está, no hace nada.
   *
   * @param record el registro
   * @throws IOException si no se puede guardar
   */
  void remove(SigningRecord record) throws IOException;

  /**
   * Borra todo el historial.
   *
   * @throws IOException si no se puede borrar
   */
  void clear() throws IOException;
}
