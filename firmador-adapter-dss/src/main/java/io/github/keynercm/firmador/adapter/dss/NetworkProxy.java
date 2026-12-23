package io.github.keynercm.firmador.adapter.dss;

import static io.github.keynercm.firmador.adapter.dss.Texts.tr;

import eu.europa.esig.dss.service.http.proxy.ProxyConfig;
import eu.europa.esig.dss.service.http.proxy.ProxyProperties;
import java.io.Serial;
import java.io.Serializable;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Servidor proxy HTTP que comparten todas las conexiones de unos servicios de confianza.
 *
 * <p>Viene apagado: el usuario lo enciende en Ajustes cuando su red no deja salir a internet sin
 * proxy. Se puede cambiar mientras el programa corre; cada consulta usa el vigente al empezar.
 */
final class NetworkProxy implements Serializable {

  @Serial private static final long serialVersionUID = 1L;

  /** Largo máximo de un nombre de servidor (RFC 1035). */
  static final int MAX_HOST_LENGTH = 253;

  /**
   * Servidor y puerto del proxy.
   *
   * @param host nombre o dirección IP del servidor
   * @param port puerto, de 1 a 65535
   */
  record Address(String host, int port) implements Serializable {

    /**
     * Valida el servidor y el puerto.
     *
     * @throws IllegalArgumentException si el servidor está vacío, es demasiado largo o tiene
     *     caracteres que no son de un nombre o una dirección IP, o el puerto está fuera de rango
     */
    Address {
      Objects.requireNonNull(host, "host");
      if (host.isEmpty() || host.length() > MAX_HOST_LENGTH || !isHostName(host)) {
        throw new IllegalArgumentException(tr("El servidor proxy no es válido: %s", host));
      }
      if (port < 1 || port > 65_535) {
        throw new IllegalArgumentException(tr("El puerto del proxy debe estar entre 1 y 65535"));
      }
    }

    /** Letras, dígitos, puntos y guiones, o una dirección IPv6 sin corchetes. */
    private static boolean isHostName(String host) {
      boolean ipv6 = host.indexOf(':') >= 0;
      for (int index = 0; index < host.length(); index++) {
        char character = host.charAt(index);
        boolean allowed =
            ipv6
                ? Character.digit(character, 16) >= 0 || character == ':' || character == '.'
                : (character >= 'a' && character <= 'z')
                    || (character >= 'A' && character <= 'Z')
                    || (character >= '0' && character <= '9')
                    || character == '.'
                    || character == '-';
        if (!allowed) {
          return false;
        }
      }
      return true;
    }
  }

  private final AtomicReference<Address> current = new AtomicReference<>();

  /**
   * Usa este proxy desde la próxima consulta.
   *
   * @param address servidor y puerto
   */
  void use(Address address) {
    current.set(Objects.requireNonNull(address, "address"));
  }

  /** Se conecta directamente, sin proxy, desde la próxima consulta. */
  void clear() {
    current.set(null);
  }

  /** {@return el proxy vigente, o vacío si las conexiones son directas} */
  Optional<Address> current() {
    return Optional.ofNullable(current.get());
  }

  /**
   * Si un nombre es el del proxy vigente: solo ese nombre puede resolverse a una dirección interna,
   * porque el proxy de una institución suele estar en su red.
   *
   * @param host nombre que se va a resolver
   * @return si es el del proxy
   */
  boolean isProxyHost(String host) {
    Address address = current.get();
    // El nombre del proxy es ASCII (se valida al crearlo): basta comparar sin mayúsculas en ASCII.
    return address != null
        && host != null
        && host.length() == address.host().length()
        && address.host().regionMatches(true, 0, host, 0, host.length());
  }

  /**
   * Configuración de DSS para una dirección de proxy.
   *
   * @param address servidor y puerto, o vacío para conexiones directas
   * @return la configuración, o {@code null} para conexiones directas
   */
  static ProxyConfig configFor(Optional<Address> address) {
    if (address.isEmpty()) {
      return null;
    }
    ProxyConfig config = new ProxyConfig();
    config.setHttpProperties(properties(address.get()));
    config.setHttpsProperties(properties(address.get()));
    return config;
  }

  private static ProxyProperties properties(Address address) {
    ProxyProperties properties = new ProxyProperties();
    properties.setHost(address.host());
    properties.setPort(address.port());
    properties.setScheme("http");
    return properties;
  }
}
