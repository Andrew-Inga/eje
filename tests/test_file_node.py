# Test del nodo de archivos: envia un binario en trozos y verifica que el
# archivo reensamblado es identico al original.
#   python3 -m unittest tests/test_file_node.py

import os
import sys
import time
import socket
import threading
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "python", "src"))

import file_node
import file_client


def puerto_libre():
    s = socket.socket()
    s.bind(("", 0))
    p = s.getsockname()[1]
    s.close()
    return p


class TestFileNode(unittest.TestCase):

    def setUp(self):
        self.puerto = puerto_libre()
        srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        srv.bind(("127.0.0.1", self.puerto))
        srv.listen()
        self.srv = srv

        def aceptar():
            while True:
                try:
                    conn, addr = srv.accept()
                except OSError:
                    return
                threading.Thread(target=file_node.manejar, args=(conn, addr), daemon=True).start()

        threading.Thread(target=aceptar, daemon=True).start()
        time.sleep(0.2)

    def tearDown(self):
        self.srv.close()

    def test_archivo_llega_identico(self):
        # crear un binario de prueba de varios trozos
        original = os.path.join(os.path.dirname(__file__), "muestra.bin")
        contenido = bytes(range(256)) * 20  # 5120 bytes, fuerza varios chunks
        with open(original, "wb") as f:
            f.write(contenido)

        resp = file_client.enviar("127.0.0.1", self.puerto, "ana", "beto", original)
        self.assertIn("archivo guardado", resp)

        # el nodo guarda en CARPETA relativa al cwd donde corre el servidor
        recibido = os.path.join(file_node.CARPETA, "muestra.bin")
        with open(recibido, "rb") as f:
            datos = f.read()

        self.assertEqual(datos, contenido)
        self.assertEqual(len(datos), 5120)

        os.remove(original)
        os.remove(recibido)


if __name__ == "__main__":
    unittest.main()
