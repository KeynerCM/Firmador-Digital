plugins { id("firmador.java-conventions") }

coverage.minimum(lines = 0.95, branches = 0.88)

description = "Casos de uso de la aplicación; dependen solo del dominio."

dependencies { api(project(":firmador-domain")) }
