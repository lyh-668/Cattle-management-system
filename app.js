async function request(url, options = {}) {
  const res = await fetch(url, options);
  if (!res.ok) {
    const text = await res.text();
    throw new Error(text || "请求失败");
  }
  const ct = res.headers.get("content-type") || "";
  if (ct.includes("application/json")) return res.json();
  return res.text();
}

function toFormBody(formData) {
  return new URLSearchParams(formData).toString();
}

async function loadDashboard() {
  const data = await request("/api/dashboard");
  document.getElementById("ticketCount").textContent = data.ticketCount;
  document.getElementById("orderCount").textContent = data.orderCount;
  document.getElementById("totalStock").textContent = data.totalStock;
  document.getElementById("salesAmount").textContent = "￥" + data.salesAmount;
}

async function loadTickets() {
  const list = await request("/api/tickets");
  const tbody = document.getElementById("ticketTable");
  const select = document.getElementById("ticketSelect");
  tbody.innerHTML = "";
  select.innerHTML = "";

  list.forEach((item) => {
    const tr = document.createElement("tr");
    tr.innerHTML = `
      <td>${item.id}</td>
      <td>${item.name}</td>
      <td>${item.scalper}</td>
      <td>${item.price}</td>
      <td>${item.stock}</td>
      <td><button data-id="${item.id}" class="delete-btn">删除</button></td>
    `;
    tbody.appendChild(tr);

    const opt = document.createElement("option");
    opt.value = item.id;
    opt.textContent = `${item.id} - ${item.name}（库存 ${item.stock}）`;
    select.appendChild(opt);
  });
}

async function loadOrders() {
  const list = await request("/api/orders");
  const tbody = document.getElementById("orderTable");
  tbody.innerHTML = "";
  list.forEach((item) => {
    const tr = document.createElement("tr");
    tr.innerHTML = `
      <td>${item.id}</td>
      <td>${item.customer}</td>
      <td>${item.ticketId}</td>
      <td>${item.amount}</td>
      <td>${item.time}</td>
    `;
    tbody.appendChild(tr);
  });
}

async function refreshAll() {
  await loadDashboard();
  await loadTickets();
  await loadOrders();
}

document.getElementById("ticketForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const formData = new FormData(e.target);
  try {
    await request("/api/tickets", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: toFormBody(formData),
    });
    e.target.reset();
    await refreshAll();
  } catch (err) {
    alert("新增失败：" + err.message);
  }
});

document.getElementById("orderForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const formData = new FormData(e.target);
  try {
    await request("/api/orders", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: toFormBody(formData),
    });
    e.target.reset();
    await refreshAll();
  } catch (err) {
    alert("下单失败：" + err.message);
  }
});

document.getElementById("ticketTable").addEventListener("click", async (e) => {
  const btn = e.target.closest(".delete-btn");
  if (!btn) return;
  const id = btn.getAttribute("data-id");
  try {
    await request("/api/tickets?id=" + encodeURIComponent(id), { method: "DELETE" });
    await refreshAll();
  } catch (err) {
    alert("删除失败：" + err.message);
  }
});

refreshAll().catch((err) => alert("初始化失败：" + err.message));
