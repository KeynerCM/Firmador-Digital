plugins { id("firmador.java-conventions") }

description = "Adaptador de acceso a la tarjeta de firma (MSCAPI y PKCS#11)."

dependencies { api(project(":firmador-domain")) }
