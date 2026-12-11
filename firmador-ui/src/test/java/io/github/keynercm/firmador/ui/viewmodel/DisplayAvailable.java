package io.github.keynercm.firmador.ui.viewmodel;

import java.util.Locale;

/** Indica si hay una pantalla donde JavaFX pueda iniciar (en Linux, X11 o Wayland). */
final class DisplayAvailable {

  private DisplayAvailable() {}

  static boolean check() {
    String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
    if (!os.contains("linux")) {
      return true;
    }
    return System.getenv("DISPLAY") != null || System.getenv("WAYLAND_DISPLAY") != null;
  }
}
