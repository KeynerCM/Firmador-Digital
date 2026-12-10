package io.github.keynercm.firmador.app;

import java.lang.module.ModuleDescriptor;
import java.util.Optional;
import picocli.CommandLine;

/** Toma la versión del descriptor del módulo, que Gradle graba al compilar. */
final class VersionProvider implements CommandLine.IVersionProvider {

  static final String UNKNOWN = "desarrollo";

  @Override
  public String[] getVersion() {
    return new String[] {"Firmador Digital " + version()};
  }

  static String version() {
    return Optional.ofNullable(FirmadorCli.class.getModule().getDescriptor())
        .flatMap(ModuleDescriptor::rawVersion)
        .orElse(UNKNOWN);
  }
}
