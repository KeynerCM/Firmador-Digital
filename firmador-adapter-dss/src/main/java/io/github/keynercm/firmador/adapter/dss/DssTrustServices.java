package io.github.keynercm.firmador.adapter.dss;

import eu.europa.esig.dss.model.x509.CertificateToken;
import eu.europa.esig.dss.model.x509.revocation.crl.CRL;
import eu.europa.esig.dss.model.x509.revocation.ocsp.OCSP;
import eu.europa.esig.dss.service.crl.OnlineCRLSource;
import eu.europa.esig.dss.service.http.commons.CommonsDataLoader;
import eu.europa.esig.dss.service.ocsp.OnlineOCSPSource;
import eu.europa.esig.dss.spi.client.http.DataLoader;
import eu.europa.esig.dss.spi.x509.aia.AIASource;
import eu.europa.esig.dss.spi.x509.aia.DefaultAIASource;
import eu.europa.esig.dss.spi.x509.revocation.RevocationSource;
import eu.europa.esig.dss.spi.x509.tsp.TSPSource;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Servicios de confianza que usa el adaptador: anclas de confianza, autoridad de sellado de tiempo
 * y fuentes de revocación (OCSP, CRL) y de emisores (AIA).
 *
 * <p>Producción usa {@link #costaRica()}: raíz nacional fijada, TSA SINPE y servicios en línea. Las
 * pruebas construyen una instancia con {@link #builder()} y una PKI local sin red.
 */
public final class DssTrustServices {

  /**
   * TSA del Sistema Nacional de Pagos Electrónicos (BCCR).
   *
   * <p>Se publica por HTTP; la integridad del sello no depende del transporte porque cada respuesta
   * viene firmada por el certificado "TSA SINPE", que se valida contra la raíz nacional.
   */
  public static final URI TSA_SINPE = URI.create("http://tsa.sinpe.fi.cr/tsaHttp/");

  /** Tiempo de espera predeterminado de cada conexión de red. */
  public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(20);

  private final List<CertificateToken> trustAnchors;
  private final TSPSource timestampSource;
  private final RevocationSource<OCSP> ocspSource;
  private final RevocationSource<CRL> crlSource;
  private final AIASource aiaSource;
  private final SwitchableTspSource switchableTimestamps;
  private final NetworkProxy proxy;

  private DssTrustServices(Builder builder) {
    this.trustAnchors = List.copyOf(builder.trustAnchors);
    this.timestampSource = builder.timestampSource;
    this.ocspSource = builder.ocspSource;
    this.crlSource = builder.crlSource;
    this.aiaSource = builder.aiaSource;
    this.switchableTimestamps =
        builder.timestampSource instanceof SwitchableTspSource switchable ? switchable : null;
    this.proxy = builder.proxy;
    if (trustAnchors.isEmpty()) {
      throw new IllegalArgumentException("Se necesita al menos un ancla de confianza");
    }
  }

  /**
   * Servicios de producción para Costa Rica con el tiempo de espera predeterminado.
   *
   * @return raíz nacional, TSA SINPE, OCSP, CRL y AIA en línea
   */
  public static DssTrustServices costaRica() {
    return costaRica(DEFAULT_TIMEOUT);
  }

  /**
   * Servicios de producción para Costa Rica.
   *
   * @param timeout tiempo máximo de cada conexión de red
   * @return raíz nacional, TSA SINPE, OCSP, CRL y AIA en línea
   */
  public static DssTrustServices costaRica(Duration timeout) {
    return costaRica(timeout, TSA_SINPE);
  }

  /**
   * Servicios de producción para Costa Rica con otra autoridad de sellado de tiempo.
   *
   * <p>La TSA se puede cambiar después con {@link #useTimestampAuthority(URI)}. Sus sellos se
   * validan contra la raíz nacional como los de la TSA SINPE: si no encadenan a ella, la firma se
   * rechaza.
   *
   * @param timeout tiempo máximo de cada conexión de red
   * @param timestampAuthority dirección HTTP o HTTPS de la TSA
   * @return raíz nacional, la TSA indicada, OCSP, CRL y AIA en línea
   * @throws IllegalArgumentException si la dirección de la TSA no es válida
   */
  public static DssTrustServices costaRica(Duration timeout, URI timestampAuthority) {
    int millis = toMillis(timeout);
    // Conexiones endurecidas: solo HTTP y HTTPS públicos, sin redirecciones y con respuestas
    // acotadas, porque las direcciones vienen de los certificados de documentos ajenos. Todas
    // comparten el proxy, apagado hasta que el usuario lo encienda.
    NetworkProxy proxy = new NetworkProxy();
    // Las CRL, el OCSP y los certificados de los emisores se recuerdan unos minutos: una firma LTA
    // consulta las mismas cadenas al ampliar, al sellar y al validar el resultado. Los sellos de
    // tiempo no se recuerdan.
    DataLoader crlLoader = new RecentResponses(SafeNetwork.documentLoader(millis, proxy));
    DataLoader ocspLoader = new RecentResponses(SafeNetwork.ocspLoader(millis, proxy));
    DefaultAIASource aia =
        new DefaultAIASource(new RecentResponses(SafeNetwork.certificateLoader(millis, proxy)));
    Builder builder =
        builder()
            .trustAnchor(TrustAnchors.nationalRoot())
            .timestampSource(new SwitchableTspSource(timestampAuthority, millis, proxy))
            // Solo respuestas OCSP vigentes: una vieja reenviada por la red se descarta.
            .ocspSource(new CurrentOcspSource(new OnlineOCSPSource(ocspLoader)))
            .crlSource(new OnlineCRLSource(crlLoader))
            .aiaSource(aia);
    builder.proxy = proxy;
    return builder.build();
  }

  /**
   * Hace pasar todas las consultas de red (TSA, OCSP, CRL y AIA) por un proxy HTTP, desde la
   * próxima.
   *
   * <p>Las direcciones que vienen de los documentos se siguen rechazando si no son públicas: se
   * resuelven en este equipo antes de pedirlas al proxy.
   *
   * @param host nombre o dirección IP del proxy
   * @param port puerto, de 1 a 65535
   * @throws IllegalArgumentException si el servidor o el puerto no son válidos
   * @throws IllegalStateException si estos servicios no se crearon con {@link #costaRica()}
   */
  public void useProxy(String host, int port) {
    onlineProxy().use(new NetworkProxy.Address(host, port));
  }

  /**
   * Vuelve a conectarse directamente, sin proxy, desde la próxima consulta.
   *
   * @throws IllegalStateException si estos servicios no se crearon con {@link #costaRica()}
   */
  public void useDirectConnection() {
    onlineProxy().clear();
  }

  /**
   * Proxy vigente, como {@code servidor:puerto}.
   *
   * @return el proxy, o vacío si las conexiones son directas o los servicios no usan la red
   */
  public Optional<String> proxy() {
    return Optional.ofNullable(proxy)
        .flatMap(NetworkProxy::current)
        .map(address -> address.host() + ":" + address.port());
  }

  private NetworkProxy onlineProxy() {
    if (proxy == null) {
      throw new IllegalStateException("Estos servicios no usan la red");
    }
    return proxy;
  }

  /**
   * Cambia la autoridad de sellado de tiempo desde la próxima firma o ampliación.
   *
   * @param address dirección HTTP o HTTPS de la TSA
   * @throws IllegalArgumentException si la dirección no es válida
   * @throws IllegalStateException si estos servicios no se crearon con {@link #costaRica()}
   */
  public void useTimestampAuthority(URI address) {
    if (switchableTimestamps == null) {
      throw new IllegalStateException("Estos servicios no usan una TSA en línea");
    }
    switchableTimestamps.switchTo(address);
  }

  /**
   * Dirección de la TSA en línea vigente.
   *
   * @return la dirección, o vacío si los servicios usan otra fuente de sellos
   */
  public Optional<URI> timestampAuthority() {
    return Optional.ofNullable(switchableTimestamps).map(SwitchableTspSource::address);
  }

  /**
   * Crea un constructor vacío.
   *
   * @return el constructor
   */
  public static Builder builder() {
    return new Builder();
  }

  List<CertificateToken> trustAnchors() {
    return trustAnchors;
  }

  Optional<TSPSource> timestampSource() {
    return Optional.ofNullable(timestampSource);
  }

  Optional<RevocationSource<OCSP>> ocspSource() {
    return Optional.ofNullable(ocspSource);
  }

  Optional<RevocationSource<CRL>> crlSource() {
    return Optional.ofNullable(crlSource);
  }

  Optional<AIASource> aiaSource() {
    return Optional.ofNullable(aiaSource);
  }

  private static int toMillis(Duration timeout) {
    Objects.requireNonNull(timeout, "timeout");
    if (timeout.isNegative() || timeout.isZero()) {
      throw new IllegalArgumentException("El tiempo de espera de red debe ser positivo");
    }
    return Math.toIntExact(timeout.toMillis());
  }

  static <T extends CommonsDataLoader> T withTimeouts(T loader, int millis) {
    loader.setTimeoutConnection(millis);
    loader.setTimeoutConnectionRequest(millis);
    loader.setTimeoutResponse(millis);
    loader.setTimeoutSocket(millis);
    return loader;
  }

  /** Constructor de {@link DssTrustServices}. */
  public static final class Builder {
    private final List<CertificateToken> trustAnchors = new ArrayList<>();
    private TSPSource timestampSource;
    private RevocationSource<OCSP> ocspSource;
    private RevocationSource<CRL> crlSource;
    private AIASource aiaSource;
    private NetworkProxy proxy;

    private Builder() {}

    /**
     * Agrega un ancla de confianza.
     *
     * @param certificate certificado raíz de confianza
     * @return este constructor
     */
    public Builder trustAnchor(CertificateToken certificate) {
      trustAnchors.add(Objects.requireNonNull(certificate, "certificate"));
      return this;
    }

    /**
     * Define la autoridad de sellado de tiempo.
     *
     * @param source fuente de sellos de tiempo
     * @return este constructor
     */
    public Builder timestampSource(TSPSource source) {
      this.timestampSource = Objects.requireNonNull(source, "source");
      return this;
    }

    /**
     * Define la fuente de respuestas OCSP.
     *
     * @param source fuente OCSP
     * @return este constructor
     */
    public Builder ocspSource(RevocationSource<OCSP> source) {
      this.ocspSource = Objects.requireNonNull(source, "source");
      return this;
    }

    /**
     * Define la fuente de listas de revocación.
     *
     * @param source fuente de CRL
     * @return este constructor
     */
    public Builder crlSource(RevocationSource<CRL> source) {
      this.crlSource = Objects.requireNonNull(source, "source");
      return this;
    }

    /**
     * Define la fuente de certificados de emisores (AIA).
     *
     * @param source fuente AIA
     * @return este constructor
     */
    public Builder aiaSource(AIASource source) {
      this.aiaSource = Objects.requireNonNull(source, "source");
      return this;
    }

    /**
     * Construye los servicios.
     *
     * @return los servicios configurados
     * @throws IllegalArgumentException si no hay anclas de confianza
     */
    public DssTrustServices build() {
      return new DssTrustServices(this);
    }
  }
}
