# Prueba de integracion de los tres nodos:
#   Java (mensajes + puente a Go), Go (ventas), Python (archivos).
# Habla con cada nodo por socket directo, sin clientes interactivos.
#   python3 -m unittest tests/test_integracion.py
#
# Requiere java y go instalados. Compila el nodo java y construye el go.

import os
import sys
import time
import socket
import shutil
import subprocess
import unittest

AQUI = os.path.dirname(__file__)
RAIZ = os.path.join(AQUI, "..")
sys.path.insert(0, os.path.join(RAIZ, "python", "src"))
import file_client

J_PORT, GO_PORT, PY_PORT = 8970, 8082, 8081


def libre(p):
    s = socket.socket()
    try:
        s.connect(("127.0.0.1", p))
        s.close()
        return False
    except OSError:
        return True


def linea(sock, contiene, espera=3.0):
    sock.settimeout(espera)
    buf = b""
    fin = time.time() + espera
    while time.time() < fin:
        try:
            buf += sock.recv(4096)
        except socket.timeout:
            break
        if contiene.encode() in buf:
            return buf.decode(errors="ignore")
    return buf.decode(errors="ignore")


class TestIntegracion(unittest.TestCase):

    @classmethod
    def setUpClass(cls):
        cls.procs = []
        # compilar java
        subprocess.run(["bash", "-c",
            "cd '%s/java' && rm -rf out && javac -cp 'lib/*' -d out src/dogmsg/*.java" % RAIZ],
            check=True)
        # construir go
        subprocess.run(["bash", "-c",
            "cd '%s/go' && go build -o /tmp/ventas_it main.go" % RAIZ], check=True)

        cls.procs.append(subprocess.Popen(["/tmp/ventas_it"],
            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL))
        cls.procs.append(subprocess.Popen(["python3",
            os.path.join(RAIZ, "python", "src", "file_node.py"), str(PY_PORT)],
            cwd="/tmp", stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL))
        cls.procs.append(subprocess.Popen(["java", "-cp", "out", "dogmsg.MessageServer", str(J_PORT)],
            cwd=os.path.join(RAIZ, "java"), stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL))
        time.sleep(2.5)

    @classmethod
    def tearDownClass(cls):
        for p in cls.procs:
            p.terminate()
        shutil.rmtree("/tmp/archivos_recibidos", ignore_errors=True)

    def conectar(self, id_):
        s = socket.socket()
        s.connect(("127.0.0.1", J_PORT))
        s.sendall(("REGISTER|%s|desktop\n" % id_).encode())
        time.sleep(0.2)
        return s

    def test_1_mensaje_dirigido(self):
        beto = self.conectar("beto")
        ana = self.conectar("ana")
        ana.sendall(b"MSG|ana|beto|hola integracion\n")
        recibido = linea(beto, "hola integracion")
        self.assertIn("MSG|ana|beto|hola integracion", recibido)
        ana.close(); beto.close()

    def test_2_venta_via_go(self):
        cli = self.conectar("cliente1")
        cli.sendall(b"SALE|cliente1|COMPRAR|Polo\n")
        recibido = linea(cli, "COMPROBANTE")
        self.assertIn("COMPROBANTE", recibido)
        cli.close()

    def test_3_archivo_via_python(self):
        ruta = "/tmp/it_muestra.bin"
        with open(ruta, "wb") as f:
            f.write(bytes(range(256)) * 16)  # 4096 bytes, varios chunks
        resp = file_client.enviar("127.0.0.1", PY_PORT, "ana", "beto", ruta)
        self.assertIn("archivo guardado", resp)
        with open("/tmp/archivos_recibidos/it_muestra.bin", "rb") as f:
            datos = f.read()
        self.assertEqual(len(datos), 4096)
        os.remove(ruta)


if __name__ == "__main__":
    unittest.main()
