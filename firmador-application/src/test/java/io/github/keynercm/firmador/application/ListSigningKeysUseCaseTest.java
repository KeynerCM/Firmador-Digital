package io.github.keynercm.firmador.application;

import static io.github.keynercm.firmador.application.Fixtures.CLOCK;
import static io.github.keynercm.firmador.application.Fixtures.NOW;
import static io.github.keynercm.firmador.application.Fixtures.key;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.SigningKey;
import java.util.List;
import org.junit.jupiter.api.Test;

class ListSigningKeysUseCaseTest {

  @Test
  void keepsOnlyValidNonRepudiationKeysSortedByExpiry() {
    SigningKey authentication = key("autenticacion", false, NOW.plusSeconds(500));
    SigningKey expired = key("vencida", true, NOW.minusSeconds(1));
    SigningKey soon = key("pronto", true, NOW.plusSeconds(100));
    SigningKey later = key("despues", true, NOW.plusSeconds(900));
    Fixtures.FakeToken token =
        new Fixtures.FakeToken(List.of(authentication, expired, soon, later));

    List<SigningKey> keys = new ListSigningKeysUseCase(CLOCK).usableKeys(token);

    assertThat(keys).extracting(SigningKey::id).containsExactly("despues", "pronto");
  }

  @Test
  void returnsEmptyWhenTheDeviceHasNoKeys() {
    assertThat(new ListSigningKeysUseCase(CLOCK).usableKeys(new Fixtures.FakeToken(List.of())))
        .isEmpty();
  }
}
