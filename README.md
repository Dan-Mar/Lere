# Lere — YouTube en Android Auto

App Android que muestra YouTube en la pantalla del coche a través de Android Auto
(probada para Galaxy Z Fold y cualquier móvil con Android 10+).

## Cómo funciona

- Se registra en Android Auto como app de categoría *navegación*, la única que puede
  dibujar libremente en la pantalla del coche.
- Sobre la superficie que da Android Auto se crea un `VirtualDisplay` con un `WebView`
  que carga `m.youtube.com`. Los toques de la pantalla táctil del coche se reenvían al WebView.
- Botones en el coche: **Buscar** (teclado/voz de Android Auto), **Atrás**, **Inicio** y **Play/Pausa**.
- **Seguridad**: con el GPS del móvil detecta si el coche se mueve (>5 km/h). En marcha la
  pantalla se tapa; opcionalmente el audio sigue sonando (se configura en la app del móvil).

## Instalación

1. Descarga el APK desde la pestaña **Actions** de GitHub (artefacto `Lere-apk`) o compílalo
   con `./gradlew assembleRelease`.
2. Instálalo en el móvil (permite "instalar apps desconocidas" para el navegador/gestor de archivos).
3. Abre **Lere** en el móvil y concede el permiso de ubicación.
4. Activa los ajustes de desarrollador de Android Auto:
   Ajustes → Dispositivos conectados → Preferencias de conexión → Android Auto →
   toca 10 veces "Versión" → menú ⋮ → Ajustes para desarrolladores → **Fuentes desconocidas**.
5. Conecta el móvil al coche y abre Lere desde el lanzador de Android Auto.

## Limitaciones

- Google no permite este tipo de apps en Play Store, por eso se instala manualmente.
- El inicio de sesión de Google puede bloquearse dentro de un WebView; YouTube funciona sin sesión.
- Los gestos de desplazamiento dependen del coche (algunos solo envían toques simples).
