plugins { id("firmador.coverage-conventions") }

description = "Casos de uso de la aplicación; dependen solo del dominio."

dependencies { api(project(":firmador-domain")) }
