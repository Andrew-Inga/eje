# Nodo de imagenes y archivos del Dog Messenger.
# Solo sockets nativos (socket) e hilos (threading), como pide la practica.
# Recibe un archivo en trozos base64 y lo reensambla.
#   python3 file_node.py 8081

import socket
import threading
import base64
import os
import sys

CARPETA = "archivos_recibidos"


class Transferencia:
    def __init__(self, nombre, total_bytes, tipo):
        self.nombre = nombre
        self.total_bytes = int(total_bytes)
        self.tipo = tipo
        self.trozos = {}

    def agregar(self, seq, datos_b64):
        self.trozos[int(seq)] = base64.b64decode(datos_b64)

    def ensamblar(self):
        datos = b"".join(self.trozos[i] for i in sorted(self.trozos))
        os.makedirs(CARPETA, exist_ok=True)
        ruta = os.path.join(CARPETA, self.nombre)
        with open(ruta, "wb") as f:
            f.write(datos)
        return ruta, len(datos)


def manejar(conn, addr):
    transfers = {}
    archivo = conn.makefile("r")
    for linea in archivo:
        linea = linea.strip()
        if not linea:
            continue
        partes = linea.split("|")
        cmd = partes[0]

        if cmd == "FILE_BEGIN":
            # FILE_BEGIN|from|to|nombre|bytes|tipo
            tid = partes[1] + "-" + partes[3]
            transfers[tid] = Transferencia(partes[3], partes[4], partes[5])
            conn.sendall(("ACK|recibiendo " + partes[3] + "\n").encode())

        elif cmd == "FILE_CHUNK":
            # FILE_CHUNK|transferId|seq|b64
            tid = partes[1]
            if tid in transfers:
                transfers[tid].agregar(partes[2], partes[3])

        elif cmd == "FILE_END":
            # FILE_END|transferId
            tid = partes[1]
            if tid in transfers:
                ruta, n = transfers[tid].ensamblar()
                print("[guardado]", ruta, n, "bytes")
                conn.sendall(("ACK|archivo guardado " + ruta + " " + str(n) + "\n").encode())
                del transfers[tid]
        else:
            print("[?] comando ignorado:", cmd)
    conn.close()


def main():
    puerto = int(sys.argv[1]) if len(sys.argv) > 1 else 8081
    srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    srv.bind(("0.0.0.0", puerto))
    srv.listen()
    print("[Nodo Python] archivos escuchando en", puerto)
    while True:
        conn, addr = srv.accept()
        threading.Thread(target=manejar, args=(conn, addr), daemon=True).start()


if __name__ == "__main__":
    main()
