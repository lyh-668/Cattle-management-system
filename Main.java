import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.io.ByteArrayOutputStream;

public class Main {
    private static final int PORT = 8080;

    private static final List<Ticket> tickets = Collections.synchronizedList(new ArrayList<>());
    private static final List<Order> orders = Collections.synchronizedList(new ArrayList<>());
    private static final AtomicInteger ticketId = new AtomicInteger(1);
    private static final AtomicInteger orderId = new AtomicInteger(1);

    public static void main(String[] args) throws IOException {
        seedData();

        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
        server.createContext("/", new StaticHandler());
        server.createContext("/api/tickets", new TicketHandler());
        server.createContext("/api/orders", new OrderHandler());
        server.createContext("/api/dashboard", new DashboardHandler());
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();

        System.out.println("黄牛管理系统已启动: http://localhost:" + PORT);
    }

    private static void seedData() {
        tickets.add(new Ticket(ticketId.getAndIncrement(), "演唱会A", "黄牛张三", 300, 3));
        tickets.add(new Ticket(ticketId.getAndIncrement(), "演唱会B", "黄牛李四", 500, 2));
        orders.add(new Order(orderId.getAndIncrement(), "顾客王五", 1, 1, LocalDateTime.now().toString()));
    }

    static class StaticHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            if ("/".equals(path)) {
                path = "/index.html";
            }

            Path file = Paths.get("." + path);
            if (!Files.exists(file) || Files.isDirectory(file)) {
                sendText(exchange, 404, "Not Found");
                return;
            }

            String contentType = "text/plain; charset=utf-8";
            if (path.endsWith(".html")) {
                contentType = "text/html; charset=utf-8";
            } else if (path.endsWith(".js")) {
                contentType = "application/javascript; charset=utf-8";
            } else if (path.endsWith(".css")) {
                contentType = "text/css; charset=utf-8";
            }

            byte[] bytes = Files.readAllBytes(file);
            Headers headers = exchange.getResponseHeaders();
            headers.set("Content-Type", contentType);
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
    }

    static class TicketHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String method = exchange.getRequestMethod();
            if ("GET".equalsIgnoreCase(method)) {
                sendJson(exchange, 200, ticketsToJson());
                return;
            }

            if ("POST".equalsIgnoreCase(method)) {
                Map<String, String> body = parseForm(exchange);
                String name = body.getOrDefault("name", "").trim();
                String scalper = body.getOrDefault("scalper", "").trim();
                int price = parseInt(body.get("price"), 0);
                int stock = parseInt(body.get("stock"), 0);

                if (name.isEmpty() || scalper.isEmpty() || price <= 0 || stock < 0) {
                    sendJson(exchange, 400, "{\"message\":\"参数不合法\"}");
                    return;
                }

                Ticket ticket = new Ticket(ticketId.getAndIncrement(), name, scalper, price, stock);
                tickets.add(ticket);
                sendJson(exchange, 200, "{\"message\":\"新增成功\"}");
                return;
            }

            if ("DELETE".equalsIgnoreCase(method)) {
                Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
                int id = parseInt(query.get("id"), -1);
                boolean removed = tickets.removeIf(t -> t.id == id);
                sendJson(exchange, 200, "{\"removed\":" + removed + "}");
                return;
            }

            sendText(exchange, 405, "Method Not Allowed");
        }
    }

    static class OrderHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String method = exchange.getRequestMethod();
            if ("GET".equalsIgnoreCase(method)) {
                sendJson(exchange, 200, ordersToJson());
                return;
            }

            if ("POST".equalsIgnoreCase(method)) {
                Map<String, String> body = parseForm(exchange);
                String customer = body.getOrDefault("customer", "").trim();
                int ticketRef = parseInt(body.get("ticketId"), -1);
                int amount = parseInt(body.get("amount"), 0);

                if (customer.isEmpty() || amount <= 0) {
                    sendJson(exchange, 400, "{\"message\":\"参数不合法\"}");
                    return;
                }

                Ticket target = null;
                for (Ticket t : tickets) {
                    if (t.id == ticketRef) {
                        target = t;
                        break;
                    }
                }
                if (target == null) {
                    sendJson(exchange, 400, "{\"message\":\"票不存在\"}");
                    return;
                }
                if (target.stock < amount) {
                    sendJson(exchange, 400, "{\"message\":\"库存不足\"}");
                    return;
                }

                target.stock -= amount;
                orders.add(new Order(orderId.getAndIncrement(), customer, ticketRef, amount, LocalDateTime.now().toString()));
                sendJson(exchange, 200, "{\"message\":\"下单成功\"}");
                return;
            }

            sendText(exchange, 405, "Method Not Allowed");
        }
    }

    static class DashboardHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            int ticketCount = tickets.size();
            int orderCount = orders.size();
            int totalStock = tickets.stream().mapToInt(t -> t.stock).sum();
            int salesAmount = 0;
            for (Order order : orders) {
                Ticket ticket = findTicket(order.ticketId);
                if (ticket != null) {
                    salesAmount += order.amount * ticket.price;
                }
            }
            String json = "{\"ticketCount\":" + ticketCount + ",\"orderCount\":" + orderCount
                    + ",\"totalStock\":" + totalStock + ",\"salesAmount\":" + salesAmount + "}";
            sendJson(exchange, 200, json);
        }
    }

    private static Ticket findTicket(int id) {
        for (Ticket t : tickets) {
            if (t.id == id) {
                return t;
            }
        }
        return null;
    }

    private static String ticketsToJson() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < tickets.size(); i++) {
            Ticket t = tickets.get(i);
            sb.append("{\"id\":").append(t.id)
                    .append(",\"name\":\"").append(escape(t.name)).append("\"")
                    .append(",\"scalper\":\"").append(escape(t.scalper)).append("\"")
                    .append(",\"price\":").append(t.price)
                    .append(",\"stock\":").append(t.stock).append("}");
            if (i < tickets.size() - 1) {
                sb.append(",");
            }
        }
        sb.append("]");
        return sb.toString();
    }

    private static String ordersToJson() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < orders.size(); i++) {
            Order o = orders.get(i);
            sb.append("{\"id\":").append(o.id)
                    .append(",\"customer\":\"").append(escape(o.customer)).append("\"")
                    .append(",\"ticketId\":").append(o.ticketId)
                    .append(",\"amount\":").append(o.amount)
                    .append(",\"time\":\"").append(escape(o.time)).append("\"}");
            if (i < orders.size() - 1) {
                sb.append(",");
            }
        }
        sb.append("]");
        return sb.toString();
    }

    private static Map<String, String> parseForm(HttpExchange exchange) throws IOException {
        String body = readBody(exchange);
        return parseQuery(body);
    }

    private static Map<String, String> parseQuery(String query) throws IOException {
        Map<String, String> map = new HashMap<>();
        if (query == null || query.trim().isEmpty()) {
            return map;
        }
        String[] pairs = query.split("&");
        for (String pair : pairs) {
            String[] kv = pair.split("=", 2);
            String k = URLDecoder.decode(kv[0], "UTF-8");
            String v = kv.length > 1 ? URLDecoder.decode(kv[1], "UTF-8") : "";
            map.put(k, v);
        }
        return map;
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int read;
        while ((read = exchange.getRequestBody().read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static int parseInt(String value, int defaultValue) {
        try {
            return Integer.parseInt(value);
        } catch (Exception e) {
            return defaultValue;
        }
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static void sendJson(HttpExchange exchange, int code, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendText(HttpExchange exchange, int code, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    static class Ticket {
        int id;
        String name;
        String scalper;
        int price;
        int stock;

        Ticket(int id, String name, String scalper, int price, int stock) {
            this.id = id;
            this.name = name;
            this.scalper = scalper;
            this.price = price;
            this.stock = stock;
        }
    }

    static class Order {
        int id;
        String customer;
        int ticketId;
        int amount;
        String time;

        Order(int id, String customer, int ticketId, int amount, String time) {
            this.id = id;
            this.customer = customer;
            this.ticketId = ticketId;
            this.amount = amount;
            this.time = time;
        }
    }
}
