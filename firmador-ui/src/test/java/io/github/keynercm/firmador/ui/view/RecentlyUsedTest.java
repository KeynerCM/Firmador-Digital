package io.github.keynercm.firmador.ui.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class RecentlyUsedTest {

  @Test
  void keepsOnlyTheMostRecentlyUsedEntries() {
    Map<Integer, String> cache = new PageThumbnails.RecentlyUsed<>(2);
    cache.put(1, "uno");
    cache.put(2, "dos");
    assertThat(cache.get(1)).isEqualTo("uno");
    cache.put(3, "tres");

    assertThat(cache).containsOnlyKeys(1, 3);
  }
}
