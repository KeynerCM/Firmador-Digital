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

  @Test
  void aCopyKeepsTheSameMaximum() {
    PageThumbnails.RecentlyUsed<Integer, String> cache = new PageThumbnails.RecentlyUsed<>(2);
    cache.put(1, "uno");
    cache.put(2, "dos");

    PageThumbnails.RecentlyUsed<Integer, String> copy = cache.clone();
    copy.put(3, "tres");

    assertThat(copy).containsOnlyKeys(2, 3);
    assertThat(cache).containsOnlyKeys(1, 2);
  }
}
