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
2. Abre **tvChome TV** en el tele y toca **Permitir ventana flotante** (solo la primera vez).
3. En el celu toca el engranaje de **Inicio** (**Tele y permisos**), pon la IP y el código del tele
   (o usa **Buscar tele**) y toca **Guardar**.
4. Toca el botón **Transmitir** del centro de la barra.
5. En el tele pulsa **Inicio** y abre YouTube, el cable u otra app: la pantalla del celu queda encima.
6. Al salir de la app en el celu queda el botón flotante (necesita "Mostrar sobre otras apps").

La barra de abajo tiene **Pantalla** (ventana o completa, tamaño, posición, recorte, orientación),
**Enlace** (directos y videos) y **Sonido** (volumen y silencio de cada audio).
**Recortar mirando** pone un recuadro sobre lo que estás viendo: arrastra sus bordes y el tele
cambia al instante. Toca **Listo** para terminar.

## Reproducir un enlace (el celu queda libre)
En el celu abre el video, toca **Compartir > tvChome** y luego **Reproducir en el tele**.
El tele lo reproduce por su cuenta, en ventana o pantalla completa. No todas las páginas funcionan.

Si el cable queda en negro, usa **Reproducir desde el celu (junto al cable)**: el celu reproduce la
página escondida y la manda como el espejo. El celu debe quedar encendido y en el mismo Wi-Fi.

Si el tele no muestra la pantalla del permiso, se puede activar por ADB:

    adb shell appops set com.tvchome.tele SYSTEM_ALERT_WINDOW allow

## A tener en cuenta
- Netflix, bancos y apps similares pueden verse en negro. Algunas apps no dejan capturar su audio.
- El sonido puede seguir saliendo en el celu: baja ahí el volumen.
- Los controles flotantes del celu también se ven en el tele, porque forman parte de la pantalla.
- El sonido del celu se mezcla con el de la app del tele: usa silenciar si molesta.
- Algunos teles no permiten la ventana sobre la entrada HDMI o de antena.
- El video viaja sin cifrar: úsalo solo en tu red de casa.
- Para instalar una versión nueva compilada en GitHub, desinstala primero la anterior.
