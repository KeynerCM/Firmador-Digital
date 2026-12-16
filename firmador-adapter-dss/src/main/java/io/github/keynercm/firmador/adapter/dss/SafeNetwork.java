package io.github.keynercm.firmador.adapter.dss;

import static io.github.keynercm.firmador.adapter.dss.Texts.tr;

import eu.europa.esig.dss.model.DSSException;
import eu.europa.esig.dss.service.http.commons.CommonsDataLoader;
import eu.europa.esig.dss.service.http.commons.CommonsHttpClientResponseHandler;
import eu.europa.esig.dss.service.http.commons.OCSPDataLoader;
import eu.europa.esig.dss.service.http.commons.TimestampDataLoader;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.SystemDefaultDnsResolver;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.io.HttpClientConnectionManager;
import org.apache.hc.client5.http.ssl.TlsSocketStrategy;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.io.SocketConfig;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;

/**
 * Conexiones de red endurecidas para los datos que vienen de los documentos (amenazas T7 y T26).
 *
 * <p>Los certificados de un PDF ajeno traen direcciones (AIA, CRL, OCSP) que DSS consulta para
 * armar la cadena, incluso antes de saber si llega a la raíz nacional. Por eso estas conexiones:
 *
 * <ul>
 *   <li>solo usan {@code http} y {@code https}: nunca {@code file://} (archivos locales o rutas de
 *       red de Windows, que filtran credenciales NTLM), {@code ldap://} ni {@code ftp://};
 *   <li>no siguen redirecciones;
 *   <li>no se conectan a direcciones internas (equipo local, redes privadas, enlace local,
 *       multidifusión): el filtro está en la resolución de nombres de la propia conexión, así que
 *       un nombre que cambia de dirección entre la consulta y la conexión tampoco lo burla;
 *   <li>leen como máximo un tamaño acotado de respuesta.
 * </ul>
 *
 * <p>La TSA la elige el usuario en Ajustes y puede estar en la red interna de su institución: su
 * conexión tiene el límite de tamaño y no sigue redirecciones, pero no filtra direcciones.
 */
final class SafeNetwork {

  /** Respuesta máxima de OCSP, TSA y certificados de emisores (AIA). */
  static final int MAX_SMALL_RESPONSE = 1024 * 1024;

  /** Respuesta máxima de una lista de revocación (CRL). */
  static final int MAX_CRL_RESPONSE = 32 * 1024 * 1024;

  private SafeNetwork() {}

  /**
   * Conexión para AIA y CRL.
   *
   * @param timeoutMillis tiempo de espera
   * @return el cargador
   */
  static CommonsDataLoader documentLoader(int timeoutMillis) {
    return harden(new DocumentLoader(), timeoutMillis, MAX_CRL_RESPONSE);
  }

  /**
   * Conexión para OCSP.
   *
   * @param timeoutMillis tiempo de espera
   * @return el cargador
   */
  static OCSPDataLoader ocspLoader(int timeoutMillis) {
    return harden(new OcspLoader(), timeoutMillis, MAX_SMALL_RESPONSE);
  }

  /**
   * Conexión para la TSA.
   *
   * @param timeoutMillis tiempo de espera
   * @return el cargador
   */
  static TimestampDataLoader timestampLoader(int timeoutMillis) {
    return harden(new TimestampLoader(), timeoutMillis, MAX_SMALL_RESPONSE);
  }

  private static <T extends CommonsDataLoader> T harden(T loader, int timeoutMillis, int maxBytes) {
    DssTrustServices.withTimeouts(loader, timeoutMillis);
    loader.setRedirectsEnabled(false);
    loader.setHttpClientResponseHandler(new BoundedResponseHandler(maxBytes));
    return loader;
  }

  /** Igual que el de DSS, pero con la resolución de nombres indicada. */
  private static HttpClientConnectionManager connectionManager(
      CommonsDataLoader loader, TlsSocketStrategy tls, SocketConfig socket, DnsResolver resolver) {
    PoolingHttpClientConnectionManager manager =
        PoolingHttpClientConnectionManagerBuilder.create()
            .setTlsSocketStrategy(tls)
            .setDefaultSocketConfig(socket)
            .setMaxConnTotal(loader.getConnectionsMaxTotal())
            .setMaxConnPerRoute(loader.getConnectionsMaxPerRoute())
            .setDnsResolver(resolver)
            .build();
    manager.setDefaultConnectionConfig(
        ConnectionConfig.custom()
            .setConnectTimeout(Timeout.ofMilliseconds(loader.getTimeoutConnection()))
            .setTimeToLive(TimeValue.ofMilliseconds(loader.getConnectionTimeToLive()))
            .build());
    return manager;
  }

  private static DSSException unsupported(String url) {
    return new DSSException(tr("Solo se consultan direcciones http y https: %s", url));
  }

  /** AIA y CRL: solo HTTP y HTTPS públicos. */
  private static final class DocumentLoader extends CommonsDataLoader {
    private static final long serialVersionUID = 1L;

    @Override
    protected HttpClientConnectionManager getConnectionManager() {
      return connectionManager(
          this, getTlsSocketStrategy(), getSocketConfig(), PublicOnlyDnsResolver.INSTANCE);
    }

    @Override
    protected byte[] fileGet(String url) {
      throw unsupported(url);
    }

    @Override
    protected byte[] ftpGet(String url) {
      throw unsupported(url);
    }

    @Override
    protected byte[] ldapGet(String url) {
      throw unsupported(url);
    }
  }

  /** OCSP: solo HTTP y HTTPS públicos. */
  private static final class OcspLoader extends OCSPDataLoader {
    private static final long serialVersionUID = 1L;

    @Override
    protected HttpClientConnectionManager getConnectionManager() {
      return connectionManager(
          this, getTlsSocketStrategy(), getSocketConfig(), PublicOnlyDnsResolver.INSTANCE);
    }

    @Override
    protected byte[] fileGet(String url) {
      throw unsupported(url);
    }

    @Override
    protected byte[] ftpGet(String url) {
      throw unsupported(url);
    }

    @Override
    protected byte[] ldapGet(String url) {
      throw unsupported(url);
    }
  }

  /** TSA: la elige el usuario; sin filtro de direcciones, pero solo HTTP y HTTPS. */
  private static final class TimestampLoader extends TimestampDataLoader {
    private static final long serialVersionUID = 1L;

    @Override
    protected byte[] fileGet(String url) {
      throw unsupported(url);
    }

    @Override
    protected byte[] ftpGet(String url) {
      throw unsupported(url);
    }

    @Override
    protected byte[] ldapGet(String url) {
      throw unsupported(url);
    }
  }

  /** Resuelve nombres y descarta las direcciones que no son públicas. */
  static final class PublicOnlyDnsResolver implements DnsResolver {
    static final PublicOnlyDnsResolver INSTANCE = new PublicOnlyDnsResolver();

    private PublicOnlyDnsResolver() {}

    @Override
    public InetAddress[] resolve(String host) throws UnknownHostException {
      InetAddress[] all = SystemDefaultDnsResolver.INSTANCE.resolve(host);
      InetAddress[] usable =
          Arrays.stream(all).filter(PublicOnlyDnsResolver::isPublic).toArray(InetAddress[]::new);
      if (usable.length == 0) {
        throw new UnknownHostException(tr("%s no es una dirección pública", host));
      }
      return usable;
    }

    @Override
    public String resolveCanonicalHostname(String host) throws UnknownHostException {
      return SystemDefaultDnsResolver.INSTANCE.resolveCanonicalHostname(host);
    }

    /**
     * Si la dirección es de internet: no es del equipo, de una red privada, de enlace local, de
     * multidifusión, compartida por el proveedor (100.64.0.0/10) ni local única de IPv6.
     */
    static boolean isPublic(InetAddress address) {
      if (address.isAnyLocalAddress()
          || address.isLoopbackAddress()
          || address.isLinkLocalAddress()
          || address.isSiteLocalAddress()
          || address.isMulticastAddress()) {
        return false;
      }
      byte[] bytes = address.getAddress();
      if (address instanceof Inet6Address) {
        return (bytes[0] & 0xfe) != 0xfc;
      }
      boolean sharedAddressSpace = (bytes[0] & 0xff) == 100 && (bytes[1] & 0xc0) == 64;
      boolean thisNetwork = bytes[0] == 0;
      return !sharedAddressSpace && !thisNetwork;
    }
  }

  /** Lee la respuesta HTTP sin pasar de un tamaño máximo. */
  static final class BoundedResponseHandler extends CommonsHttpClientResponseHandler {
    private final int maxBytes;

    BoundedResponseHandler(int maxBytes) {
      this.maxBytes = maxBytes;
    }

    @Override
    protected byte[] getContent(HttpEntity entity) throws IOException {
      if (entity == null) {
        return new byte[0];
      }
      try (InputStream in = entity.getContent()) {
        byte[] content = in.readNBytes(maxBytes + 1);
        if (content.length > maxBytes) {
          throw new IOException(tr("La respuesta del servidor supera %d bytes", maxBytes));
        }
        return content;
      }
    }
  }
}
