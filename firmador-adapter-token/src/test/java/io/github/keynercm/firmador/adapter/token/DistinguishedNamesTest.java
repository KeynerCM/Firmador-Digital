package io.github.keynercm.firmador.adapter.token;

import static org.assertj.core.api.Assertions.assertThat;

import javax.security.auth.x500.X500Principal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DistinguishedNamesTest {

  @Test
  void readsTheCommonNameOfACostaRicanCertificate() {
    X500Principal principal =
        new X500Principal(
            "CN=ANA PRUEBA (FIRMA), OU=CIUDADANO, O=PERSONA FISICA, C=CR,"
                + " SERIALNUMBER=CPF-01-0000-0000");

    assertThat(DistinguishedNames.commonName(principal)).contains("ANA PRUEBA (FIRMA)");
  }

  @Test
  void unescapesSpecialCharacters() {
    X500Principal principal = new X500Principal("CN=\"Pérez, Ana + Co\", O=Ejemplo");

    assertThat(DistinguishedNames.commonName(principal)).contains("Pérez, Ana + Co");
  }

  @Test
  void readsTheSerialNumberWithTheHolderId() {
    X500Principal principal =
        new X500Principal(
            "CN=PRUEBA (FIRMA), O=PERSONA FISICA, C=CR, SERIALNUMBER=CPF-01-0234-0567");

    assertThat(DistinguishedNames.serialNumber(principal)).contains("CPF-01-0234-0567");
    assertThat(DistinguishedNames.serialNumber(new X500Principal("CN=Sin serie"))).isEmpty();
  }

  @Test
  void isEmptyWhenThereIsNoCommonName() {
    assertThat(DistinguishedNames.commonName(new X500Principal("O=Sin CN, C=CR"))).isEmpty();
  }

  @Test
  void readsAValueThatJavaWritesAsHexadecimalText() {
    // Java escribe con #hex los atributos sin nombre corto; aquí, un CN que es un UTF8String.
    assertThat(DistinguishedNames.value("#0c03414243")).contains("ABC");
    assertThat(DistinguishedNames.value("#1e0400f1004f")).contains("ñO");
    assertThat(DistinguishedNames.value("#130350525545")).isEmpty(); // largo que no coincide
  }

  @Test
  void aCommonNameThatIsNotTextFallsBackToTheWholeName() {
    // Un CN con un entero en lugar de texto: no se muestra «#020105» como si fuera el nombre.
    assertThat(DistinguishedNames.commonName(new X500Principal("CN=#020105, O=Ejemplo"))).isEmpty();
  }

  @Test
  void readsHexadecimalEscapesAsUtf8() {
    assertThat(DistinguishedNames.value("Mu\\C3\\B1oz\\2C Ana")).contains("Muñoz, Ana");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"fin\\", "\\C3", "\\FF\\FE", "#", "#0", "#zz00", "#0c", "#0c8401", "#0c830000"})
  void rejectsMalformedValues(String raw) {
    assertThat(DistinguishedNames.value(raw)).isEmpty();
  }

  @Test
  void readsLongBerLengths() {
    String text = "x".repeat(200);
    String hex = "0c81c8" + "78".repeat(200);

    assertThat(DistinguishedNames.value("#" + hex)).contains(text);
  }
}
