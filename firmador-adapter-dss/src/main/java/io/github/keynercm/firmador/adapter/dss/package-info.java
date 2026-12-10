/**
 * Adaptador de firma y validación PAdES basado en EU DSS.
 *
 * <p>Implementa los puertos {@link io.github.keynercm.firmador.domain.PdfSigner} y {@link
 * io.github.keynercm.firmador.domain.SignatureValidator}. Usa la TSA SINPE para los sellos de
 * tiempo y la raíz nacional de Costa Rica como única ancla de confianza.
 */
package io.github.keynercm.firmador.adapter.dss;
