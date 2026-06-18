# Dog Messenger — PC4 CC4P1

Chat distribuido para desktop y movil que soporta texto, imagenes y archivos.
Practica 4 de Programacion Concurrente y Distribuida (CC4P1), ciclo 2026-1.

Cada nodo se escribe en un lenguaje distinto y se comunica solo con sockets
nativos. No se usa websocket, socketio, frameworks, RabbitMQ ni librerias de
comunicacion. Cada nodo usa hilos para atender varios clientes a la vez.

## Inicio rapido

Requisitos en la maquina: Java (JDK 17 o mas), Go y Python 3. Los jar de ZXing
para el QR ya vienen en java/lib, no hay que instalar nada mas.

1. Clonar el repo y entrar a la carpeta del proyecto:

```
git clone https://github.com/Melissa1221/dogmessenger-pc4.git
cd dogmessenger-pc4
```

2. Levantar los tres nodos servidores de una vez (compila Java y Go y arranca todo):

```
bash levantar.sh
```

Deja esa terminal abierta (Ctrl+C detiene todo).

3. En otra terminal, abrir un cliente con interfaz (desde la carpeta java):

```
cd java
java -cp "out:lib/*" dogmsg.ChatDesktop
```

Conectar con host 127.0.0.1, puerto 8899, un id y una clave. Abrir una segunda
ventana con otro id y la misma clave para chatear entre las dos.

Para correr las pruebas automaticas:

```
python3 -m unittest discover -s tests -p "test_*.py" -v
```

Mas abajo hay el detalle de cada nodo, el protocolo y cada funcion.

## Grupo y reparto

| Integrante | Lenguaje | Nodo |
|---|---|---|
| Melissa Iman | Java | Mensajes (core del chat) |
| Andrew Inga | Python | Imagenes y archivos |
| Junior | Go | Ventas y metricas |

## Arquitectura

```
  Cliente desktop (Swing)        Cliente movil (consola)
            \                          /
             \                        /
              Nodo de mensajes (Java, puerto 8899)
              routing por id, grupos, historial
               /                        \
              /                          \
  Nodo imagenes/archivos (Python)   Nodo ventas (Go)
```

El nodo de mensajes es el centro. Los clientes se conectan a el, y este reenvia
las transferencias de archivos al nodo Python y las operaciones de venta al nodo Go.

## Protocolo comun

Todos los nodos hablan el mismo formato: una linea por mensaje, campos separados
por `|`, terminada en salto de linea. El payload de texto viaja cifrado (E2E);
el nodo solo enruta, no descifra.

```
REGISTER|id|tipo                       tipo = desktop | mobile
MSG|from|to|texto                      mensaje a un usuario
GROUP_CREATE|gid|a,b,c                  crear grupo
GROUP_MSG|from|gid|texto                mensaje a un grupo
FILE_BEGIN|from|to|nombre|bytes|tipo    tipo = img | file
FILE_CHUNK|transferId|seq|b64           un trozo del archivo
FILE_END|transferId
HISTORY_REQ|id|desdeTs                  pedir historial (al clonar por QR)
HISTORY_DATA|to|linea
CLONE_QR|emisor|token                   el QR lleva host:puerto + token
SALE|from|accion|datos                  operacion de venta
ACK|texto                               confirmacion o error
```

La definicion en Java esta en `java/src/dogmsg/Protocol.java`. Los nodos Python
y Go deben replicar exactamente estos comandos.

## Estructura del repo

Cada lenguaje vive en su carpeta. Mantener este orden para que el grupo se guie:

```
dogmessenger/
  README.md              este archivo
  java/                  nodo de mensajes (Melissa)
    src/dogmsg/
      Protocol.java       comandos del protocolo
      MessageServer.java  servidor NIO con routing, grupos e historial
      ChatClient.java     cliente de consola para pruebas
  python/                nodo de imagenes y archivos (Andrew)
    src/
  go/                    nodo de ventas y metricas (Junior)
    src/
  docs/                  diagramas, informe y presentacion
```

Reglas para todos:
- Solo sockets nativos del lenguaje, nada de librerias de comunicacion.
- Usar hilos para atender clientes en paralelo.
- No subir binarios ni temporales (`.class`, `__pycache__`, `out/`, etc.).
- Probar en LAN y WIFI con varias PCs, no solo en localhost.

## Levantar todo de una vez

Un solo comando compila y arranca los tres nodos (Java, Go, Python):

```
bash levantar.sh
```

Deja esa terminal abierta (Ctrl+C detiene todo) y abre los clientes en otra:

```
cd java && java -cp "out:lib/*" dogmsg.ChatDesktop
```

Notas:
- levantar.sh arranca solo los nodos servidores (mensajes, ventas, archivos),
  no los clientes. Cada cliente es un usuario distinto y se abre aparte.
- Para una conversacion hacen falta al menos dos clientes (dos ventanas), uno
  por usuario. Conectar cada uno con un id distinto y la misma clave para leerse.
- Para probar en LAN o WIFI, en el cliente cambiar host 127.0.0.1 por la IP de
  la PC que corre levantar.sh.

## Nodo de mensajes (Java)

Compilar y correr el servidor (los jar de ZXing van en java/lib):

```
cd java
javac -cp "lib/*" -d out src/dogmsg/*.java
java -cp out dogmsg.MessageServer 8899
```

Probar con dos clientes en otras terminales:

```
java -cp out dogmsg.ChatClient 127.0.0.1 8899 melissa
java -cp out dogmsg.ChatClient 127.0.0.1 8899 andrew
```

En la terminal de melissa escribir `andrew hola` y el mensaje llega solo a andrew.
Para LAN o WIFI, reemplazar `127.0.0.1` por la IP de la PC que corre el servidor.

### Clonado por QR

El servidor entrega un token, se codifica en una imagen QR y el otro equipo la lee
para clonar el historial. ZXing solo codifica y lee imagenes, no comunica por red,
asi que no rompe la regla de no usar librerias de comunicacion.

Demo de punta a punta (servidor en otra terminal):

```
java -cp "out:lib/*" dogmsg.CloneDemo 127.0.0.1 8899
```

Genera /tmp/clone_qr.png, lo lee y clona el historial completo del usuario emisor
(mensajes enviados y recibidos).

### Encriptacion punto a punto

Si se pasa una clave compartida como cuarto argumento, el cliente cifra el texto
con AES antes de enviarlo y lo descifra al recibir. El servidor solo enruta el
texto cifrado, nunca ve el contenido.

```
java -cp out dogmsg.ChatClient 127.0.0.1 8899 ana perrito
java -cp out dogmsg.ChatClient 127.0.0.1 8899 beto perrito
```

Ana y beto comparten la clave perrito y se leen en claro. Quien no tenga la clave
solo ve la cadena cifrada en base64. El cifrado esta en Crypto.java.

### Cliente desktop (Swing)

Ventana con la apariencia del Dog Messenger del enunciado: cabecera azul con el
logo del perrito, burbujas de chat (verde a la derecha para lo propio, blanco a la
izquierda para lo recibido) y barra de envio. El logo esta en java/assets/dog.png.
Usa el mismo protocolo, cifrado y clonado que el cliente de consola.

```
java -cp "out:lib/*" dogmsg.ChatDesktop
```

Se conecta poniendo host, puerto, id y clave; luego se escribe el id del destino
y el mensaje. Hay que ejecutarlo desde la carpeta java para que encuentre
assets/dog.png.

Como clonar un chat con el QR (paso a paso):
1. En el equipo origen (por ejemplo ana, ya conectada) presionar Mi QR.
   Se abre una ventana con el QR y se guarda el PNG en java/qr/qr_ana.png.
2. En el equipo destino, abrir otra ventana ChatDesktop y conectarse con otro id.
3. Presionar Leer QR, elegir el PNG del paso 1 (el selector abre la carpeta qr).
4. El historial del chat de ana aparece en la ventana destino: queda clonado.

Importante: el QR es para que otro cliente Dog Messenger lo lea con Leer QR, no
para la camara del celular. Si se escanea con el telefono solo muestra el texto
host:puerto:token, que es justo lo que el QR codifica. Para dos PCs distintas hay
que conectarse con la IP real de la PC que corre los nodos, no 127.0.0.1.

## Nodo de imagenes y archivos (Python)

Servidor de archivos con socket y threading de la stdlib. Recibe un archivo en
trozos base64 y lo reensambla en la carpeta archivos_recibidos.

```
python3 python/src/file_node.py 8081
python3 python/src/file_client.py 127.0.0.1 8081 ana beto /ruta/al/archivo
```

## Cliente movil (Kotlin / Android)

App Android en mobile/ que es el cliente movil del enunciado. Se registra como
tipo mobile y habla el mismo protocolo y cifrado que el desktop (sockets nativos
de Java, sin frameworks de comunicacion; ZXing solo para el QR). Lo importante del
movil: escanea el QR del desktop con la camara para clonar su chat.

Forma facil (un solo comando): enciende el emulador, compila, instala y abre la app.

```
bash levantar-movil.sh
```

Requiere Android Studio instalado (SDK + un emulador creado). Los nodos servidores
se levantan aparte con bash levantar.sh.

En la app, el host depende de donde corre:
- Emulador en la misma Mac: host 10.0.2.2 (el emulador no ve 127.0.0.1 de la PC).
- Telefono real en la misma WiFi: la IP LAN de la PC (ej. ipconfig getifaddr en0).
Puerto 8899, un id y una clave compartida (la misma que el desktop para leerse).

Forma manual de compilar (necesita el JDK 17-21 de Android Studio, no el del sistema):

```
cd mobile
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew :app:assembleDebug
```

El APK queda en mobile/app/build/outputs/apk/debug/app-debug.apk.

## Tests

```
python3 -m unittest discover -s tests -p "test_*.py" -v
```

- test_file_node: envia un binario en trozos y verifica que llega identico.
- test_integracion: levanta los tres nodos (Java, Go, Python) y prueba mensaje
  dirigido, venta via Go reinyectada al chat, y archivo via Python.

## Pendiente

- Diagramas de arquitectura y de protocolo, informe y presentacion.
