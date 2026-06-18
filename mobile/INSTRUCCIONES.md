# Cliente movil - Dog Messenger (Kotlin / Android)

App Android que es el cliente movil del enunciado. Se registra como tipo `mobile`
y habla el mismo protocolo y cifrado que el cliente desktop, usando solo sockets
nativos (`java.net.Socket`). ZXing se usa solo para generar y leer el QR.

## Requisitos

- Android Studio instalado (trae el SDK y un JDK 17-21).
- Un emulador creado, o un telefono Android con depuracion USB.
- El Java del sistema (26) NO sirve para compilar; hay que usar el JDK de Studio.

## Forma facil: un solo comando

Desde la carpeta del proyecto (`dogmessenger/`):

```
bash levantar-movil.sh
```

Enciende el emulador si no hay ninguno, compila el APK, lo instala y abre la app.
Los nodos servidores se levantan aparte con `bash levantar.sh`.

## Forma manual

Compilar el APK (desde `dogmessenger/mobile/`):

```
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew :app:assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`.

Instalar y abrir en un dispositivo o emulador conectado:

```
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.example.dogmessenger/.MainActivity
```

## Como conectar

En la pantalla de conexion poner host, puerto, id y clave.

- **host**: depende de donde corre la app.
  - Emulador en la misma PC: `10.0.2.2` (el emulador ve a la PC con esa direccion,
    no con 127.0.0.1).
  - Telefono real en la misma red WiFi: la IP LAN de la PC que corre los nodos
    (en mac: `ipconfig getifaddr en0`).
- **puerto**: `8899`.
- **id**: un nombre de usuario, por ejemplo `andrew`.
- **clave**: la misma clave que use el desktop, para leerse los mensajes cifrados.

## Que se puede probar

- Chat 1 a 1 con cifrado E2E entre el movil y el desktop.
- Grupos: boton Grupo.
- Ventas: boton Ventas (registrar, comprar, seguimiento, reporte).
- Mi QR: genera el QR de este chat para que otro lo escanee.
- Escanear: usa la camara para leer el QR de un desktop y clonar su historial.
  Esto es lo central del movil segun el enunciado: el movil clona el chat del
  desktop leyendo su QR con la camara.

## Archivos del codigo (en app/src/main/java/com/example/dogmessenger/)

- `Protocol.kt`: comandos del protocolo, igual que el del servidor.
- `Crypto.kt`: cifrado AES E2E, compatible byte a byte con el desktop.
- `ChatClient.kt`: socket nativo con hilo lector, registra como mobile.
- `QrUtil.kt`: genera el QR con ZXing.
- `MainActivity.kt`: pantalla de conexion.
- `ChatActivity.kt`: pantalla de chat, grupos, ventas y QR.
- `ChatAdapter.kt`: burbujas del chat.
