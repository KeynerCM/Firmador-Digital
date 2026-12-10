package io.github.keynercm.firmador.adapter.dss;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * Configuración del adaptador DSS.
 *
 * @param timestampAuthority URL de la autoridad de sellado de tiempo (RFC 3161); vacía solo en
 *     pruebas sin red
 * @param networkTimeout tiempo máximo de cada conexión a la TSA, OCSP, CRL o AIA
 */
public record DssSettings(Optional<URI> timestampAuthority, Duration networkTimeout) {

  /**
   * TSA del Sistema Nacional de Pagos Electrónicos (BCCR).
   *
   * <p>El servicio se publica por HTTP; la integridad del sello no depende del transporte porque
   * cada respuesta viene firmada por el certificado "TSA SINPE", que se valida contra la raíz
   * nacional.
   */
  public static final URI TSA_SINPE = URI.create("http://tsa.sinpe.fi.cr/tsaHttp/");

  /** Valida la configuración. */
  public DssSettings {
    Objects.requireNonNull(timestampAuthority, "timestampAuthority");
    Objects.requireNonNull(networkTimeout, "networkTimeout");
    if (networkTimeout.isNegative() || networkTimeout.isZero()) {
      throw new IllegalArgumentException("El tiempo de espera de red debe ser positivo");
    }
  }

  /**
   * Configuración de producción: TSA SINPE y 20 segundos de espera por conexión.
   *
   * @return la configuración
   */
  public static DssSettings costaRica() {
    return new DssSettings(Optional.of(TSA_SINPE), Duration.ofSeconds(20));
  }
}
