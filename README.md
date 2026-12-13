# tvChome

Ve la pantalla de tu celu (Android 10 o superior) en un tele con Google TV / Android TV, por Wi-Fi.

## 1. Generar los instaladores en GitHub
1. Crea un repositorio y sube todo el contenido de esta carpeta, incluida `.github`.
2. Entra en la pestaña **Actions** y espera a que "Compilar APK" termine en verde (varios minutos).
3. Abre esa ejecución y descarga **tvChome-APK**. Es un zip con `celu-debug.apk` y `tele-debug.apk`.

Si la carpeta `.github` no se sube (suele estar oculta), en GitHub elige **Add file > Create new file**,
escribe como nombre `.github/workflows/compilar.yml` y pega el contenido de ese archivo.

## 2. Instalar
- **Celu:** abre `celu-debug.apk` y permite instalar apps de origen desconocido.
- **Tele:** pasa `tele-debug.apk` con la app "Send Files to TV" (en celu y tele) o con un pendrive,
  y ábrelo con un explorador de archivos.

## 3. Usar
1. Conecta celu y tele a la misma red Wi-Fi.
2. Abre **tvChome TV** en el tele: muestra la IP y un código.
3. En el celu toca **Buscar tele** (o escribe la IP), pon el código y toca **Iniciar transmisión**.
4. Para usar la burbuja o forzar horizontal/vertical, permite "Mostrar sobre otras apps".

## A tener en cuenta
- Netflix, bancos y apps similares pueden verse en negro. Algunas apps no dejan capturar su audio.
- El sonido puede seguir saliendo en el celu: baja ahí el volumen.
- La burbuja también se ve en el tele, porque forma parte de la pantalla.
- El video viaja sin cifrar: úsalo solo en tu red de casa.
- Para instalar una versión nueva compilada en GitHub, desinstala primero la anterior.
