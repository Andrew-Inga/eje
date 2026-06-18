# Data para el informe — PC4 Dog Messenger

Toda la informacion del proyecto para redactar el informe. Cada seccion tiene
lo implementado, como funciona y que imagen usar. Las imagenes estan en
docs/informe/imagenes/.

## 1. Datos del proyecto

- Curso: CC4P1 Programacion Concurrente y Distribuida, ciclo 2026-1
- Practica: 04, chat distribuido Dog Messenger
- Grupo de 3, un lenguaje por nodo (requisito del enunciado para grupos de 3)
- Repositorio: https://github.com/Melissa1221/dogmessenger-pc4

Reparto:

| Integrante | Lenguaje | Nodo |
|---|---|---|
| Melissa Iman | Java | Mensajes (core del chat) |
| Andrew Inga | Python | Imagenes y archivos |
| Junior | Go | Ventas y metricas |

## 2. Que pedia el enunciado y que se cumplio

| Requisito | Estado | Donde |
|---|---|---|
| Chat desktop y movil con id de usuario | Hecho | ChatDesktop.java (desktop) y app Kotlin en mobile/ (movil, registra como mobile) |
| Clonar chat por QR | Hecho | QrClone.java + boton Mi QR / Leer QR |
| Grupos de chat | Hecho | boton Grupo en la GUI + GROUP_CREATE / GROUP_MSG |
| Envio de texto, imagenes y archivos | Hecho | boton Archivo en la GUI: el servidor Java reenvia los trozos al nodo Python |
| Actualizar historial al clonar | Hecho | HISTORY_REQ con token |
| Encriptacion punto a punto | Hecho | Crypto.java (AES) |
| Modulo de ventas en un nodo | Hecho | nodo Go main.go |
| Solo sockets nativos | Cumplido | NIO en Java, socket en Python, net en Go |
| Sin websocket, socketio, frameworks, MQ | Cumplido | nada de eso se uso |
| Hilos para desempeno | Cumplido | Selector + hilos en Java, threading en Python, goroutines en Go |
| Cluster de nodos en LAN y WIFI | Soportado | los nodos atan a 0.0.0.0, se cambia 127.0.0.1 por la IP real |

## 3. Arquitectura

Imagen: imagenes/arquitectura.png

El nodo de mensajes (Java) es el centro. Los clientes desktop y movil se conectan
a el. Cuando llega una transferencia de archivo la reenvia al nodo Python, y cuando
llega una operacion de venta la reenvia al nodo Go y devuelve la respuesta al chat.

- Nodo mensajes (Java, puerto 8899): acepta clientes, enruta mensajes por id de
  usuario, maneja grupos, guarda historial, emite tokens de clonado y hace de puente
  hacia los otros dos nodos.
- Nodo archivos (Python, puerto 8081): recibe archivos en trozos base64 y los
  reensambla.
- Nodo ventas (Go, puerto 8082): registra clientes, genera comprobantes, hace
  seguimiento de pedidos, da reportes, y persiste en un archivo de texto.

## 4. Tecnologias usadas (por nodo)

Nodo de mensajes (Java):
- Java NIO no bloqueante: Selector, ServerSocketChannel, SocketChannel, SelectionKey.
- Un solo hilo de seleccion atiende muchos clientes (multiplexacion de eventos).
- Estructuras concurrentes: ConcurrentHashMap para clientes, grupos e historial.
- Buffer de lectura por conexion y cola de escritura por conexion.
- Cliente desktop con Swing (ventana, burbujas de chat, logo).
- Cifrado AES con javax.crypto, clave derivada con SHA-256, payload en base64.
- QR con la libreria ZXing (solo codifica y lee imagenes, no comunica por red).

Nodo de archivos (Python):
- Modulo socket y threading de la libreria estandar, sin dependencias externas.
- Un hilo por conexion (threading.Thread).
- Reensamblado de trozos ordenados por numero de secuencia.

Nodo de ventas (Go):
- Paquete net de la libreria estandar (net.Listen, Accept).
- Una goroutine por conexion.
- sync.Mutex para proteger la base de datos en memoria de accesos concurrentes.
- Persistencia en archivo de texto con los comprobantes.

Cliente movil (Kotlin / Android):
- App Android nativa en Kotlin (Views + XML, sin Jetpack Compose), minSdk 24.
- Se conecta con java.net.Socket (socket nativo); la red corre en un hilo aparte
  (Thread / corutina), nunca en el hilo principal de Android.
- Se registra como tipo mobile, lo que distingue movil de desktop en el servidor.
- Cifrado AES E2E identico al del desktop (SHA-256 + AES + Base64), verificado
  compatible byte a byte: lo que cifra el desktop el movil lo descifra y viceversa.
- ZXing para generar el QR (Mi QR) y la camara con zxing-android-embedded para
  escanear el QR del desktop y clonar su historial (lo central del movil segun el
  enunciado). ZXing solo codifica/lee imagenes, no comunica por red.
- RecyclerView para las burbujas del chat; AlertDialog para grupos y ventas.
- Permisos INTERNET y CAMERA; usesCleartextTraffic para conectarse por IP sin TLS.
- Archivos: Protocol.kt, Crypto.kt, ChatClient.kt, QrUtil.kt, MainActivity.kt,
  ChatActivity.kt, ChatAdapter.kt en mobile/app/src/main/java/.

## 5. Protocolo de comunicacion

Imagen: usar la tabla siguiente como diagrama de protocolo (o redibujarla).

Todos los nodos hablan el mismo formato: una linea por mensaje, campos separados
por barra vertical, terminada en salto de linea. El payload de texto del chat viaja
cifrado; el nodo de mensajes solo enruta, nunca descifra.

```
REGISTER|id|tipo                       tipo = desktop | mobile
MSG|from|to|texto                      mensaje a un usuario (texto cifrado si hay clave)
GROUP_CREATE|gid|a,b,c                  crear grupo
GROUP_MSG|from|gid|texto                mensaje a un grupo
FILE_BEGIN|from|to|nombre|bytes|tipo    inicia envio de archivo, tipo = img | file
FILE_CHUNK|transferId|seq|b64           un trozo del archivo en base64
FILE_END|transferId                     fin del envio
HISTORY_REQ|token                       pedir historial presentando el token del QR
HISTORY_DATA|emisor|linea               una linea de historial
CLONE_QR|emisor|token                   token para el QR de clonado
SALE|cliente|accion|datos               operacion de venta (al nodo Go)
ACK|texto                               confirmacion o error
```

Acciones de venta (campo accion del comando SALE):
- REGISTRAR_CLIENTE: da de alta un cliente.
- COMPRAR: genera un comprobante y descuenta del inventario simulado.
- SEGUIMIENTO: consulta el estado de un pedido.
- ACTUALIZAR_ESTADO: cambia el estado de un comprobante.
- REPORTE: devuelve metricas (total de ventas, ingresos, clientes activos).

## 6. Flujos principales (para explicar en el informe)

Mensaje 1 a 1 con cifrado:
1. El cliente cifra el texto con AES usando la clave compartida.
2. Envia MSG|from|to|cifrado al nodo de mensajes.
3. El nodo guarda en el historial de ambos y entrega solo al destinatario.
4. El cliente receptor descifra con la misma clave y lo muestra.
El nodo nunca ve el texto en claro: ahi esta el punto a punto.

Clonado por QR:
1. El usuario presiona Mi QR; el servidor genera un token y lo asocia a su id.
2. La GUI dibuja una imagen QR con host, puerto y token, y guarda el PNG en la
   carpeta java/qr/ (facil de encontrar para la demo).
3. Otro equipo presiona Leer QR, elige ese PNG, lo decodifica y manda HISTORY_REQ
   con el token.
4. El servidor resuelve el token al id del emisor y le envia su historial, que
   aparece clonado en la ventana destino.

Desde el movil (app Kotlin) el clonado es mas directo: el movil escanea el QR del
desktop con la camara, extrae el token y pide el historial. Asi un movil clona el
chat de un desktop, tal como pide el enunciado.

Envio de archivo:
1. El emisor parte el archivo en trozos de 1024 bytes y los codifica en base64.
2. Manda FILE_BEGIN, luego un FILE_CHUNK por trozo, y al final FILE_END.
3. El nodo Python ordena los trozos por secuencia y reensambla el archivo identico.

Venta sincronizada con el chat:
1. El cliente manda SALE al nodo de mensajes.
2. El nodo abre un socket al nodo Go, le pasa la operacion y recibe la respuesta.
3. La respuesta se reinyecta al chat como mensaje del VentasBot.

## 7. Pruebas (evidencia para el informe)

Se escribieron pruebas automaticas con unittest de Python:

- test_file_node: envia un binario de varios trozos y verifica que el archivo
  reensamblado es identico byte a byte al original.
- test_integracion: levanta los tres nodos reales (Java, Go, Python) y verifica
  los cinco flujos del enunciado: mensaje dirigido, grupos, venta completa
  (registrar, comprar, seguimiento, reporte), archivo por el chat (Java reenvia los
  trozos al Python) y clonado por QR con historial.

Comando para correrlas:

```
python3 -m unittest discover -s tests -p "test_*.py" -v
```

Resultado: 6 pruebas, todas pasan (Ran 6 tests ... OK).

Tambien hay demos manuales: CloneDemo para el clonado por QR, y el script
levantar.sh que arranca los tres nodos de una vez.

## 8. Imagenes disponibles

- imagenes/arquitectura.png: diagrama de la arquitectura de nodos (lo pide el enunciado).
- imagenes/protocolo.png: diagrama de protocolo, secuencia de mensajes entre el
  cliente y los nodos para registro, mensaje cifrado, archivo, venta y clonado por
  QR (lo pide el enunciado).
- imagenes/gui-chat.png: captura real de dos clientes (ana y beto) chateando a la
  vez con cifrado activo (ambos con la clave perrito). Muestra el routing dirigido
  y las burbujas a cada lado. Es la mejor evidencia de funcionamiento.
- imagenes/gui-qr.png: captura real del boton Mi QR abriendo la ventana con el QR
  de clonado del chat de ana. Evidencia de que el clonado por QR funciona en la GUI.
- imagenes/grupos-chat.png: captura de un grupo (pc4) con tres usuarios reales
  (melissa, andrew, junior): melissa envia al grupo y andrew y junior reciben.
- imagenes/movil-conexion.png: pantalla de conexion de la app movil (host, puerto,
  id, clave). Util para mostrar la app Kotlin corriendo en el emulador.
- imagenes/movil-chat.png: el cliente movil (Kotlin, izquierda) y el desktop (Java,
  derecha) chateando en ambos sentidos con cifrado E2E. Prueba que movil y desktop
  interoperan a traves del nodo de mensajes.
- imagenes/ventas-chat.png: captura del modulo de ventas funcionando en el chat:
  registrar cliente, comprar (comprobante) y reporte de metricas, todo via VentasBot.
- imagenes/logo-dog.png: logo del Dog Messenger (del enunciado).

Faltaria, si se quiere, una captura del archivo recibido por el nodo Python. Se
puede tomar al correr la demo.

## 9. Despliegue en LAN y WIFI

Los tres nodos atan a 0.0.0.0, asi que aceptan conexiones de otras PCs. Para
probar en red real, en el cliente se cambia 127.0.0.1 por la IP de la PC que
corre los nodos (se ve con ifconfig o ipconfig). El puerto se mantiene.
