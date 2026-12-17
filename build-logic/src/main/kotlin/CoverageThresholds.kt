import java.math.BigDecimal
import org.gradle.api.provider.Property

/**
 * Cobertura mínima de un módulo, en líneas y en ramas (0 a 1). Cada módulo fija la suya algo por
 * debajo de lo que tiene hoy: el umbral evita que baje, no la mide.
 */
abstract class CoverageThresholds {
  /** Fracción mínima de líneas cubiertas. */
  abstract val lines: Property<BigDecimal>

  /** Fracción mínima de ramas cubiertas. */
  abstract val branches: Property<BigDecimal>

  /**
   * Fija los dos mínimos.
   *
   * @param lines fracción de líneas, por ejemplo 0.85
   * @param branches fracción de ramas, por ejemplo 0.70
   */
  fun minimum(lines: Double, branches: Double) {
    this.lines.set(BigDecimal.valueOf(lines))
    this.branches.set(BigDecimal.valueOf(branches))
  }
}
