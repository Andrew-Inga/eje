package main

import (
	"bufio"
	"fmt"
	"net"
	"os"
	"strings"
	"sync"
	"time"
)

var mu sync.Mutex
var contadorVentas int

type BaseDeDatos struct {
	mu       sync.Mutex
	clientes map[string]string
	pedidos  map[string]string
	ventas   int
	ingresos float64
}

var db = BaseDeDatos{
	clientes: make(map[string]string),
	pedidos:  make(map[string]string),
}

func main() {
	puerto := ":8082"
	ln, err := net.Listen("tcp", puerto)
	if err != nil {
		fmt.Println("Error al iniciar el nodo de ventas:", err)
		return
	}
	defer ln.Close()

	fmt.Println("[Nodo Go] Servidor de Ventas escuchando en", puerto)

	for {
		conn, err := ln.Accept()
		if err != nil {
			fmt.Println("Error aceptando conexión:", err)
			continue
		}
		go manejarConexion(conn)
	}
}

func manejarConexion(conn net.Conn) {
	defer conn.Close()
	lector := bufio.NewReader(conn)

	for {
		linea, err := lector.ReadString('\n')
		if err != nil {
			fmt.Println("Conexión cerrada:", conn.RemoteAddr())
			return
		}

		linea = strings.TrimSpace(linea)
		partes := strings.Split(linea, "|")

		if len(partes) == 0 {
			continue
		}

		comando := partes[0]
		switch comando {
		case "SALE":
			procesarVenta(conn, partes)
		default:
			fmt.Println("Comando no reconocido o ignorado:", comando)
		}
	}
}

func procesarVenta(conn net.Conn, partes []string) {
	if len(partes) < 4 {
		enviar(conn, "ACK|Error: Comando SALE incompleto")
		return
	}

	cliente := partes[1]
	accion := partes[2]
	datos := partes[3]

	db.mu.Lock()
	defer db.mu.Unlock()

	switch accion {
	case "REGISTRAR_CLIENTE":
		db.clientes[cliente] = datos
		fmt.Printf("[Registro] Cliente: %s\n", cliente)
		enviar(conn, fmt.Sprintf("ACK|Cliente %s registrado", cliente))

	case "COMPRAR":
		db.ventas++
		db.ingresos += 50.0 // Precio simulado
		comprobante := fmt.Sprintf("COMPROBANTE-%04d", db.ventas)

		db.pedidos[comprobante] = "En preparación"

		fecha := time.Now().Format("2006-01-02 15:04:05")
		file, err := os.OpenFile("registro_ventas.txt", os.O_APPEND|os.O_CREATE|os.O_WRONLY, 0644)
		if err != nil {
			fmt.Println("Error al abrir el archivo:", err)
		} else {
			lineaRegistro := fmt.Sprintf("%s | Cliente: %s | Producto: %s | %s\n", fecha, cliente, datos, comprobante)
			file.WriteString(lineaRegistro)
			file.Close()
			fmt.Print("[Guardado en TXT] " + lineaRegistro)
		}

		enviar(conn, fmt.Sprintf("MSG|VentasBot|%s|Tu pedido %s fue procesado. %s", cliente, datos, comprobante))

	case "SEGUIMIENTO":
		// acepta el comprobante completo (COMPROBANTE-0001) o solo el numero (0001 o 1)
		comprobante := normalizarComprobante(datos)
		estado, existe := db.pedidos[comprobante]
		if existe {
			enviar(conn, fmt.Sprintf("MSG|VentasBot|%s|El estado de tu pedido %s es: %s", cliente, comprobante, estado))
		} else {
			enviar(conn, fmt.Sprintf("ACK|Error: No se encontro el pedido %s", comprobante))
		}

	case "ACTUALIZAR_ESTADO":
		info := strings.Split(datos, ",")
		if len(info) == 2 {
			idComprobante := info[0]
			nuevoEstado := info[1]
			if _, ok := db.pedidos[idComprobante]; ok {
				db.pedidos[idComprobante] = nuevoEstado
				enviar(conn, "ACK|Estado actualizado correctamente a: "+nuevoEstado)
			}
		}

	case "REPORTE":
		reporte := fmt.Sprintf("TotalVentas:%d,IngresosTotales:%.2f,ClientesActivos:%d", db.ventas, db.ingresos, len(db.clientes))
		fmt.Println("[Reporte Solicitado Generado]")
		enviar(conn, fmt.Sprintf("ACK|METRICAS|%s", reporte))
	}
}

func enviar(conn net.Conn, mensaje string) {
	conn.Write([]byte(mensaje + "\n"))
}

// Acepta el comprobante completo o solo el numero y devuelve COMPROBANTE-XXXX.
func normalizarComprobante(dato string) string {
	dato = strings.TrimSpace(dato)
	if strings.HasPrefix(dato, "COMPROBANTE-") {
		return dato
	}
	// si es solo el numero, rellenar a 4 digitos con el prefijo
	num := strings.TrimLeft(dato, "0")
	if num == "" {
		num = "0"
	}
	for len(num) < 4 {
		num = "0" + num
	}
	return "COMPROBANTE-" + num
}

func cargarHistorial() {
	file, err := os.Open("registro_ventas.txt")
	if err != nil {
		fmt.Println("[Info] No hay historial previo, iniciando base de datos en limpio.")
		return
	}
	defer file.Close()

	scanner := bufio.NewScanner(file)
	for scanner.Scan() {
		linea := scanner.Text()

		db.ventas++

		partes := strings.Split(linea, "|")
		if len(partes) >= 4 {
			comprobanteGuardado := strings.TrimSpace(partes[3])

			db.pedidos[comprobanteGuardado] = "Recuperado del historial"
		}
	}
	fmt.Printf("[Info] Historial cargado. Se recuperaron %d pedidos. El proximo sera el %04d\n", db.ventas, db.ventas+1)
}
