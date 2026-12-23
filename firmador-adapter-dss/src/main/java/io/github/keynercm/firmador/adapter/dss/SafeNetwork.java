package io.github.keynercm.firmador.adapter.dss;

import static io.github.keynercm.firmador.adapter.dss.Texts.tr;

import eu.europa.esig.dss.model.DSSException;
import eu.europa.esig.dss.service.http.commons.CommonsDataLoader;
import eu.europa.esig.dss.service.http.commons.CommonsHttpClientResponseHandler;
import eu.europa.esig.dss.service.http.commons.OCSPDataLoader;
import eu.europa.esig.dss.service.http.commons.TimestampDataLoader;
import eu.europa.esig.dss.spi.client.http.Protocol;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.SystemDefaultDnsResolver;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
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
 *
 * <p>Con un proxy ({@link NetworkProxy}, apagado por defecto) quien se conecta al destino es el
 * proxy, y la resolución de la conexión solo ve el nombre del proxy, que sí puede ser interno. Por
 * eso, antes de cada consulta por el proxy, el nombre del destino se resuelve aquí y se rechaza si
 * alguna de sus direcciones no es pública. Un nombre que cambie de dirección entre esta consulta y
 * la del proxy queda fuera de ese control: es el riesgo que acepta quien enciende el proxy.
 */
final class SafeNetwork {

  /** Respuesta máxima de OCSP, TSA y certificados de emisores (AIA). */
  static final int MAX_SMALL_RESPONSE = 1024 * 1024;

  /** Respuesta máxima de una lista de revocación (CRL). */
  static final int MAX_CRL_RESPONSE = 32 * 1024 * 1024;

  private SafeNetwork() {}

  /**
   * Conexión para listas de revocación (CRL).
   *
   * @param timeoutMillis tiempo de espera
   * @return el cargador
   */
  static CommonsDataLoader documentLoader(int timeoutMillis) {
    return documentLoader(timeoutMillis, new NetworkProxy());
  }

  /**
   * Conexión para listas de revocación (CRL), por el proxy vigente si lo hay.
   *
   * @param timeoutMillis tiempo de espera
   * @param proxy proxy compartido
   * @return el cargador
   */
  static CommonsDataLoader documentLoader(int timeoutMillis, NetworkProxy proxy) {
    return harden(new DocumentLoader(proxy), timeoutMillis, MAX_CRL_RESPONSE);
  }

  /**
   * Conexión para certificados de emisores (AIA): un certificado no pasa de unos pocos KiB.
   *
   * @param timeoutMillis tiempo de espera
   * @return el cargador
   */
  static CommonsDataLoader certificateLoader(int timeoutMillis) {
    return certificateLoader(timeoutMillis, new NetworkProxy());
  }

  /**
   * Conexión para certificados de emisores (AIA), por el proxy vigente si lo hay.
   *
   * @param timeoutMillis tiempo de espera
   * @param proxy proxy compartido
   * @return el cargador
   */
  static CommonsDataLoader certificateLoader(int timeoutMillis, NetworkProxy proxy) {
    return harden(new DocumentLoader(proxy), timeoutMillis, MAX_SMALL_RESPONSE);
  }

  /**
   * Conexión para OCSP.
   *
   * @param timeoutMillis tiempo de espera
   * @return el cargador
   */
  static OCSPDataLoader ocspLoader(int timeoutMillis) {
    return ocspLoader(timeoutMillis, new NetworkProxy());
  }

  /**
   * Conexión para OCSP, por el proxy vigente si lo hay.
   *
   * @param timeoutMillis tiempo de espera
   * @param proxy proxy compartido
   * @return el cargador
   */
  static OCSPDataLoader ocspLoader(int timeoutMillis, NetworkProxy proxy) {
    return harden(new OcspLoader(proxy), timeoutMillis, MAX_SMALL_RESPONSE);
  }

  /**
   * Conexión para la TSA.
   *
   * @param timeoutMillis tiempo de espera
   * @return el cargador
   */
  static TimestampDataLoader timestampLoader(int timeoutMillis) {
    return timestampLoader(timeoutMillis, new NetworkProxy());
  }

  /**
   * Conexión para la TSA, por el proxy vigente si lo hay.
   *
   * @param timeoutMillis tiempo de espera
   * @param proxy proxy compartido
   * @return el cargador
   */
  static TimestampDataLoader timestampLoader(int timeoutMillis, NetworkProxy proxy) {
    return harden(new TimestampLoader(proxy), timeoutMillis, MAX_SMALL_RESPONSE);
  }

  /**
   * Hilos que cortan las descargas que pasan de su tiempo total. DSS crea por omisión un ejecutor
   * por cargador, con hilos que no son daemon y que nunca cierra: impedirían que el programa
   * termine al cerrar la ventana. Este lo comparten todos los cargadores y sus hilos son daemon.
   */
  private static final ScheduledThreadPoolExecutor DOWNLOAD_DEADLINES = downloadDeadlines();

  private static ScheduledThreadPoolExecutor downloadDeadlines() {
    ScheduledThreadPoolExecutor executor =
        new ScheduledThreadPoolExecutor(
            2,
            task -> {
              Thread thread = new Thread(task, "firmador-limite-de-descarga");
              thread.setDaemon(true);
              return thread;
            });
    executor.setRemoveOnCancelPolicy(true);
    return executor;
  }

  private static <T extends CommonsDataLoader> T harden(T loader, int timeoutMillis, int maxBytes) {
    DssTrustServices.withTimeouts(loader, timeoutMillis);
    loader.setAcceptedProtocols(List.of(Protocol.HTTP, Protocol.HTTPS));
    loader.setRequestTimeoutExecutor(DOWNLOAD_DEADLINES);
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

  /**
   * Comprueba, antes de pedirlo por el proxy, que el destino de una consulta sea público.
   *
   * @param url dirección que se va a consultar
   * @throws DSSException si la dirección no es válida, no se puede resolver o alguna de sus
   *     direcciones no es pública
   */
  static void requirePublicDestination(String url) {
    String host;
    try {
      host = new URI(url).getHost();
    } catch (URISyntaxException e) {
      throw new DSSException(tr("La dirección no es válida: %s", url), e);
    }
    if (host == null || host.isBlank()) {
      throw new DSSException(tr("La dirección no es válida: %s", url));
    }
    InetAddress[] all;
    try {
      all = SystemDefaultDnsResolver.INSTANCE.resolve(host);
    } catch (UnknownHostException e) {
      throw new DSSException(
          tr("No se consulta %s por el proxy: este equipo no pudo resolver el nombre", host), e);
    }
    // Todas, no solo alguna: el proxy puede elegir cualquiera de las direcciones del nombre.
    if (all.length == 0 || !Arrays.stream(all).allMatch(PublicOnlyDnsResolver::isPublic)) {
      throw new DSSException(tr("%s no es una dirección pública", host));
    }
  }

  /** Aplica el proxy vigente al cliente de una consulta y, si lo hay, revisa el destino. */
  private static void prepare(
      CommonsDataLoader loader, NetworkProxy proxy, String url, boolean publicOnly) {
    Optional<NetworkProxy.Address> current = proxy.current();
    loader.setProxyConfig(NetworkProxy.configFor(current));
    if (publicOnly && current.isPresent()) {
      requirePublicDestination(url);
    }
  }

  /** AIA y CRL: solo HTTP y HTTPS públicos. */
  private static final class DocumentLoader extends CommonsDataLoader {
    private static final long serialVersionUID = 1L;

    private final NetworkProxy proxy;

    DocumentLoader(NetworkProxy proxy) {
      this.proxy = proxy;
    }

    @Override
    protected synchronized CloseableHttpClient getHttpClient(String url) {
      prepare(this, proxy, url, true);
      return super.getHttpClient(url);
    }

    @Override
    protected HttpClientConnectionManager getConnectionManager() {
      return connectionManager(
          this, getTlsSocketStrategy(), getSocketConfig(), new PublicOrProxyResolver(proxy));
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

    private final NetworkProxy proxy;

    OcspLoader(NetworkProxy proxy) {
      this.proxy = proxy;
    }

    @Override
    protected synchronized CloseableHttpClient getHttpClient(String url) {
      prepare(this, proxy, url, true);
      return super.getHttpClient(url);
    }

    @Override
    protected HttpClientConnectionManager getConnectionManager() {
      return connectionManager(
          this, getTlsSocketStrategy(), getSocketConfig(), new PublicOrProxyResolver(proxy));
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

    private final NetworkProxy proxy;

    TimestampLoader(NetworkProxy proxy) {
      this.proxy = proxy;
    }

    @Override
    protected synchronized CloseableHttpClient getHttpClient(String url) {
      prepare(this, proxy, url, false);
      return super.getHttpClient(url);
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

  /**
   * Resuelve el nombre del proxy vigente tal cual, aunque sea interno, y cualquier otro solo a
   * direcciones públicas.
   */
  static final class PublicOrProxyResolver implements DnsResolver {
    private final NetworkProxy proxy;

    PublicOrProxyResolver(NetworkProxy proxy) {
      this.proxy = proxy;
    }

    @Override
    public InetAddress[] resolve(String host) throws UnknownHostException {
      return proxy.isProxyHost(host)
          ? SystemDefaultDnsResolver.INSTANCE.resolve(host)
          : PublicOnlyDnsResolver.INSTANCE.resolve(host);
    }

    @Override
    public String resolveCanonicalHostname(String host) throws UnknownHostException {
      return SystemDefaultDnsResolver.INSTANCE.resolveCanonicalHostname(host);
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
     * multidifusión, compartida por el proveedor (100.64.0.0/10), de pruebas, reservada ni local
     * única de IPv6. Las direcciones IPv6 que llevan una IPv4 dentro (NAT64, 6to4, compatibles) se
     * juzgan por esa IPv4, y Teredo se rechaza porque la suya va ofuscada.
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
        return isPublicIpv6(bytes);
      }
      return isPublicIpv4(bytes);
    }

    private static boolean isPublicIpv4(byte[] bytes) {
      int first = bytes[0] & 0xff;
      int second = bytes[1] & 0xff;
      int third = bytes[2] & 0xff;
      boolean thisNetwork = first == 0;
      boolean privateOrLocal =
          first == 10
              || first == 127
              || (first == 172 && (second & 0xf0) == 16)
              || (first == 192 && second == 168)
              || (first == 169 && second == 254);
      boolean sharedAddressSpace = first == 100 && (second & 0xc0) == 64;
      boolean protocolAssignments = first == 192 && second == 0 && third == 0;
      boolean documentation =
          (first == 192 && second == 0 && third == 2)
              || (first == 198 && second == 51 && third == 100)
              || (first == 203 && second == 0 && third == 113);
      boolean benchmarking = first == 198 && (second & 0xfe) == 18;
      boolean reservedOrBroadcast = first >= 224;
      return !thisNetwork
          && !privateOrLocal
          && !sharedAddressSpace
          && !protocolAssignments
          && !documentation
          && !benchmarking
          && !reservedOrBroadcast;
    }

    private static boolean isPublicIpv6(byte[] bytes) {
      if ((bytes[0] & 0xfe) == 0xfc) {
        return false; // fc00::/7, local única
      }
      if (startsWith(bytes, 0x20, 0x01, 0x00, 0x00) || startsWith(bytes, 0x20, 0x01, 0x0d, 0xb8)) {
        return false; // Teredo y documentación
      }
      if (startsWith(bytes, 0x20, 0x02)) {
        return isPublicIpv4(Arrays.copyOfRange(bytes, 2, 6)); // 6to4
      }
      boolean nat64 =
          startsWith(bytes, 0x00, 0x64, 0xff, 0x9b, 0, 0, 0, 0, 0, 0, 0, 0)
              || startsWith(bytes, 0x00, 0x64, 0xff, 0x9b, 0x00, 0x01);
      boolean compatible = startsWith(bytes, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
      if (nat64 || compatible) {
        return isPublicIpv4(Arrays.copyOfRange(bytes, 12, 16));
      }
      return true;
    }

    private static boolean startsWith(byte[] bytes, int... prefix) {
      for (int i = 0; i < prefix.length; i++) {
        if ((bytes[i] & 0xff) != prefix[i]) {
          return false;
        }
      }
      return true;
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
