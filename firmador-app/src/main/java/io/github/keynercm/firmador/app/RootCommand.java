package io.github.keynercm.firmador.app;

import picocli.CommandLine.Command;

/** Comando raíz: agrupa los subcomandos y la ayuda. */
@Command(
    name = "firmador",
    mixinStandardHelpOptions = true,
    versionProvider = VersionProvider.class,
    description = "Firma y valida documentos PDF con la firma digital de Costa Rica.",
    subcommands = {
      ListCertificatesCommand.class,
      SignCommand.class,
      ValidateCommand.class,
      ExtendCommand.class,
      BatchCommand.class,
      StampCommand.class
    })
final class RootCommand {}
