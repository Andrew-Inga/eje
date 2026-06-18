#!/usr/bin/env bash
# Levanta los tres nodos del Dog Messenger en una sola corrida.
#   Java (mensajes)  -> puerto 8899
#   Go   (ventas)    -> puerto 8082
#   Python (archivos)-> puerto 8081
# Ctrl+C para detener todo.
#   bash levantar.sh

cd "$(dirname "$0")"
RAIZ="$(pwd)"

echo "== compilando nodo java =="
( cd java && javac -cp "lib/*" -d out src/dogmsg/*.java ) || { echo "fallo el compilado java"; exit 1; }

echo "== compilando nodo go =="
( cd go && go build -o /tmp/ventas main.go ) || { echo "fallo el compilado go"; exit 1; }

# detener nodos previos por si quedaron corriendo
pkill -f dogmsg.MessageServer 2>/dev/null
pkill -f /tmp/ventas 2>/dev/null
pkill -f file_node.py 2>/dev/null
sleep 1

echo "== levantando nodos =="
/tmp/ventas &
PID_GO=$!
python3 python/src/file_node.py 8081 &
PID_PY=$!
( cd java && java -cp out dogmsg.MessageServer 8899 ) &
PID_JAVA=$!

echo ""
echo "nodos arriba:"
echo "  java mensajes -> 127.0.0.1:8899"
echo "  go ventas     -> 127.0.0.1:8082"
echo "  python files  -> 127.0.0.1:8081"
echo ""
echo "abre los clientes en otra terminal, por ejemplo:"
echo "  cd java && java -cp \"out:lib/*\" dogmsg.ChatDesktop"
echo ""
echo "Ctrl+C para detener todo"

# al recibir Ctrl+C, matar los tres
trap 'echo; echo "deteniendo nodos..."; kill $PID_GO $PID_PY $PID_JAVA 2>/dev/null; exit 0' INT
wait
