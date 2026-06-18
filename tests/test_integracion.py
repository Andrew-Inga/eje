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

    def test_2_grupo(self):
        a = self.conectar("ga")
        b = self.conectar("gb")
        c = self.conectar("gc")
        a.sendall(b"GROUP_CREATE|equipo|ga,gb,gc\n")
        time.sleep(0.3)
        a.sendall(b"GROUP_MSG|ga|equipo|hola equipo\n")
        rb = linea(b, "hola equipo")
        rc = linea(c, "hola equipo")
        self.assertIn("GROUP_MSG|ga|equipo|hola equipo", rb)
        self.assertIn("GROUP_MSG|ga|equipo|hola equipo", rc)
        a.close(); b.close(); c.close()

    def test_3_venta_completa(self):
        cli = self.conectar("cliente1")
        cli.sendall(b"SALE|cliente1|REGISTRAR_CLIENTE|cliente1@uni.pe\n")
        self.assertIn("registrado", linea(cli, "registrado"))
        cli.sendall(b"SALE|cliente1|COMPRAR|Polo\n")
        self.assertIn("COMPROBANTE", linea(cli, "COMPROBANTE"))
        cli.sendall(b"SALE|cliente1|SEGUIMIENTO|0001\n")
        self.assertIn("preparaci", linea(cli, "preparaci"))
        cli.sendall(b"SALE|cliente1|REPORTE|-\n")
        self.assertIn("METRICAS", linea(cli, "METRICAS"))
        cli.close()

    def test_4_archivo_por_el_chat(self):
        # el archivo viaja por el servidor Java, que lo reenvia al nodo Python
        import base64
        contenido = bytes(range(256)) * 16  # 4096 bytes
        emisor = self.conectar("fa")
        receptor = self.conectar("fb")
        nombre = "doc_it.bin"
        tid = "fa-" + nombre
        emisor.sendall(("FILE_BEGIN|fa|fb|%s|%d|file\n" % (nombre, len(contenido))).encode())
        time.sleep(0.2)
        seq = 0
        for i in range(0, len(contenido), 1024):
            trozo = contenido[i:i+1024]
            b64 = base64.b64encode(trozo).decode()
            emisor.sendall(("FILE_CHUNK|%s|%d|%s\n" % (tid, seq, b64)).encode())
            seq += 1
        emisor.sendall(("FILE_END|%s\n" % tid).encode())
        # el receptor recibe el aviso de archivo por el chat
        aviso = linea(receptor, "archivo recibido", 4.0)
        self.assertIn("archivo recibido", aviso)
        # y el nodo Python guardo el archivo identico
        time.sleep(0.4)
        with open("/tmp/archivos_recibidos/" + nombre, "rb") as f:
            datos = f.read()
        self.assertEqual(datos, contenido)
        emisor.close(); receptor.close()

    def test_5_clonado_qr(self):
        ana = self.conectar("qa")
        ana.sendall(b"MSG|qa|qb|hola historial\n")
        time.sleep(0.2)
        ana.sendall(b"CLONE_QR|qa|REQUEST\n")
        resp = linea(ana, "CLONE_QR|qa|")
        token = resp.split("CLONE_QR|qa|")[1].split("\n")[0].strip()
        self.assertTrue(token.startswith("TK"))
        # otro cliente clona con el token
        clon = self.conectar("qa-clon")
        clon.sendall(("HISTORY_REQ|%s\n" % token).encode())
        hist = linea(clon, "hola historial", 3.0)
        self.assertIn("hola historial", hist)
        ana.close(); clon.close()


if __name__ == "__main__":
    unittest.main()
