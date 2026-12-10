# Publicación de Recordat

## Estado y versiones

La primera versión permanente será 1.0 (versionCode=1). Se ha autorizado una
instalación limpia porque no hay recordatorios guardados. La firma nueva no
actualiza una instalación con otro certificado. No desinstalar hasta tener el
APK permanente verificado y disponible.

La fuente de versión es `version.properties`. Mantener siempre
`applicationId=com.manuel.recordatorios`. Para cada publicación posterior aumentar
versionCode y cambiar versionName (X.Y o X.Y.Z). Ejemplo: 1.1 / 2.
El workflow comprueba etiquetas v* y releases, incluidos borradores, rechaza una
versión repetida y exige un código superior al anterior. Las etiquetas v* deben
reservarse para versiones Android. No borrar etiquetas para reutilizar códigos.

## Wrapper y compilación

Gradle Wrapper oficial 8.9, Java 17, Android SDK 35, AGP 8.7.3.
`scripts/verify-wrapper.sh` verifica el JAR antes de ejecutarlo; el Wrapper
verifica la distribución mediante distributionSha256Sum.
Fuente de los checksums: https://gradle.org/release-checksums/#v8.9

En Windows con JDK 17 y Android SDK instalados:

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleRelease :app:lintDebug :app:lintRelease --no-daemon
```

`Generar APK` valida ambas variantes y lint en pushes a main y pull requests.
Solo entrega el APK debug, que tiene firma de prueba y no se usa para actualizar
la distribución permanente. La variante release queda sin firmar hasta el paso
de firma del workflow manual.

## Crear la clave: intervención local del propietario

No enviar claves, contraseñas o Base64 al chat. Base64 no cifra la clave.
Hacer estos pasos en una consola privada, fuera del repositorio, con JDK 17
instalado y `keytool` disponible. El agente no necesita ver las contraseñas.

1. Elegir una carpeta privada fuera de este repositorio y de carpetas compartidas.
   Abrir PowerShell en esa carpeta. Ejecutar:

   ```powershell
   keytool -genkeypair -v -keystore recordat-release.jks -storetype JKS -alias recordat -keyalg RSA -keysize 3072 -validity 10000
   ```

   Responder a los datos del certificado. Crear contraseñas robustas mediante
   las preguntas interactivas: no incluirlas en el comando. Conservar contraseña
   del almacén, contraseña de la clave y alias `recordat` en un gestor de
   contraseñas. Si se pulsa Enter para la contraseña de clave, es la misma del
   almacén.

2. Guardar dos copias cifradas de `recordat-release.jks` en lugares independientes.
   Verificar que una copia se abre con `keytool -list -keystore RUTA_DE_LA_COPIA`.
   Perder esta clave impide actualizar instalaciones firmadas con ella.

3. Abrir https://github.com/mgcr37-code/Recordat/settings/secrets/actions y crear
   estos **Repository secrets**, sin incluir comillas ni saltos adicionales:

   | Nombre | Contenido |
   | --- | --- |
   | RECORDAT_KEYSTORE_PASSWORD | Contraseña del almacén |
   | RECORDAT_KEY_ALIAS | recordat |
   | RECORDAT_KEY_PASSWORD | Contraseña de la clave |
   | RECORDAT_KEYSTORE_BASE64 | Contenido obtenido en el siguiente paso |

4. En la misma carpeta privada, copiar Base64 al portapapeles sin mostrarlo:

   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path .\recordat-release.jks).Path)) | Set-Clipboard
   ```

   Pegar únicamente en el valor de RECORDAT_KEYSTORE_BASE64 y guardar.
   Limpiar el portapapeles con `Set-Clipboard -Value ''` y eliminar esa entrada
   del historial del portapapeles de Windows si está activado.

5. Consultar la huella pública del certificado:

   ```powershell
   keytool -list -v -keystore recordat-release.jks -alias recordat
   ```

   En Settings > Secrets and variables > Actions > Variables, crear la variable
   **RECORDAT_CERT_SHA256** con la huella SHA256 completa (64 dígitos hexadecimales;
   se aceptan dos puntos). La huella pública permite detectar una clave distinta.

## Crear el borrador y verificar

1. Solo después de configurar y respaldar la clave, ejecutar Actions >
   Publicar Recordat > Run workflow > main.
2. El workflow compila sin acceso a credenciales, alinea, firma, verifica firma
   y huella esperada, genera SHA256SUMS.txt y crea exclusivamente un borrador.
   Las contraseñas llegan a apksigner mediante variables de entorno. El almacén
   temporal se borra al terminar, también si falla la firma. No se carga como
   artifact ni se añade al repositorio.
3. Revisar Releases: el borrador incluye el commit exacto, versionCode, APK y
   checksum. Descargar ambos y comparar `Get-FileHash .\Recordat-v1.0.apk` con
   SHA256SUMS.txt. Verificar certificado con Android SDK:
   `apksigner verify --verbose --print-certs Recordat-v1.0.apk`.
4. Probar instalación limpia y creación/recepción de recordatorios en un teléfono.
   El éxito de compilación no demuestra funcionamiento en el dispositivo.
   Publicar el borrador solo después de esa revisión.
5. Para actualizaciones, usar la misma clave, aumentar versiones y probar
   instalación encima de la versión permanente anterior conservando sus datos.

No se ha creado todavía una clave permanente ni se afirma que un APK permanente
esté firmado hasta completar los pasos y comprobar la ejecución real.
