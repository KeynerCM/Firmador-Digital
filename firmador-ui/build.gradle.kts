plugins { id("firmador.javafx-conventions") }

coverage.minimum(lines = 0.75, branches = 0.55)

description = "Interfaz gráfica JavaFX (patrón MVVM)."

dependencies { api(project(":firmador-application")) }
