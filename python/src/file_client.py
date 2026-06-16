# Cliente que envia un archivo al nodo de archivos, partido en trozos base64.
#   python3 file_client.py 127.0.0.1 8081 ana beto /ruta/al/archivo

import socket
import base64
import os
import sys

TROZO = 1024  # bytes por trozo antes de codificar


def enviar(host, puerto, origen, destino, ruta):
    nombre = os.path.basename(ruta)
    total = os.path.getsize(ruta)
    tipo = "img" if nombre.lower().endswith((".png", ".jpg", ".jpeg")) else "file"
    tid = origen + "-" + nombre

    s = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    s.connect((host, puerto))

    s.sendall("FILE_BEGIN|{}|{}|{}|{}|{}\n".format(origen, destino, nombre, total, tipo).encode())
    with open(ruta, "rb") as f:
        seq = 0
        while True:
            datos = f.read(TROZO)
            if not datos:
                break
            b64 = base64.b64encode(datos).decode()
            s.sendall("FILE_CHUNK|{}|{}|{}\n".format(tid, seq, b64).encode())
            seq += 1
    s.sendall("FILE_END|{}\n".format(tid).encode())

    # el nodo manda dos ACK: uno al iniciar y otro al guardar; esperar el de guardado
    lector = s.makefile("r")
    resp = ""
    for linea in lector:
        resp = linea.strip()
        if "archivo guardado" in resp:
            break
    s.close()
    return resp


if __name__ == "__main__":
    host, puerto = sys.argv[1], int(sys.argv[2])
    origen, destino, ruta = sys.argv[3], sys.argv[4], sys.argv[5]
    print(enviar(host, puerto, origen, destino, ruta))
