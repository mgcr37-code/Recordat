# Publicación de Recordat

## Versiones
Mantener applicationId com.manuel.recordatorios. Antes de publicar cada nueva versión, incrementar versionCode (entero) y versionName en app/build.gradle. La versión actual es 1.0 (1). No reutilizar etiquetas publicadas.

## Firma
No desinstalar la aplicación instalada. Comparar su certificado con el de la clave que se pretende utilizar (apksigner verify --print-certs). Si no coincide, implementar y probar una exportación/importación de recordatorios antes de migrar. Una clave nueva no permite actualizar una instalación firmada con otra clave.

Guardar la clave fuera del repositorio y mantener una copia cifrada. Configurar en Settings > Secrets and variables > Actions los secretos RECORDAT_KEYSTORE_BASE64, RECORDAT_KEYSTORE_PASSWORD, RECORDAT_KEY_ALIAS y RECORDAT_KEY_PASSWORD. No publicar valores ni claves en commits o chats.

## Publicación
Ejecutar manualmente Publicar Recordat desde main. Revisar el borrador de GitHub Releases, verificar el APK y probarlo en un dispositivo de prueba antes de publicar. Generar APK sigue disponible para compilaciones de depuración.

## Gradle Wrapper
Con Gradle 8.9 y Java 17 ejecutar gradle wrapper --gradle-version 8.9 --distribution-type bin. Revisar y agregar gradlew, gradlew.bat, gradle/wrapper/gradle-wrapper.jar y gradle/wrapper/gradle-wrapper.properties. Verificar el checksum oficial de la distribución y del JAR. Después adaptar ambos workflows para utilizar ./gradlew. Hasta entonces se conserva Gradle 8.9 instalado por setup-gradle.
