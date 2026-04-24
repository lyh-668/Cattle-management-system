let currentUser = null;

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

function isAdmin() {
  return currentUser && currentUser.role === "ADMIN";
}

function showLoginSection() {
  document.getElementById("loginSection").style.display = "block";
  document.getElementById("mainSection").style.display = "none";
}

function showMainSection() {
  document.getElementById("loginSection").style.display = "none";
  document.getElementById("mainSection").style.display = "block";

  if (currentUser) {
    document.getElementById("currentUser").textContent = "用户：" + currentUser.username;
    document.getElementById("userRole").textContent =
      "角色：" + (currentUser.role === "ADMIN" ? "管理员" : "操作员");
  }
}

async function checkLoginStatus() {
  try {
    const data = await request("/api/user");
    if (data.loggedIn) {
      currentUser = {
        username: data.username,
        role: data.role
      };
      showMainSection();
      await refreshAll();
    } else {
      currentUser = null;
      showLoginSection();
    }
  } catch (err) {
    currentUser = null;
    showLoginSection();
  }
}

async function login(username, password) {
  const formData = new FormData();
  formData.append("username", username);
  formData.append("password", password);

  const data = await request("/api/login", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: toFormBody(formData)
  });

  if (data.success) {
    currentUser = {
      username: data.username,
      role: data.role
    };
    return true;
  }
  return false;
}

async function logout() {
  await request("/api/logout", { method: "POST" });
  currentUser = null;
  showLoginSection();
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
    let deleteButton = "";
    if (isAdmin()) {
      deleteButton = `<button data-id="${item.id}" class="delete-btn">删除</button>`;
    } else {
      deleteButton = '<span class="no-permission">无权限</span>';
    }
    tr.innerHTML = `
      <td>${item.id}</td>
      <td>${item.name}</td>
      <td>${item.scalper}</td>
      <td>${item.price}</td>
      <td>${item.stock}</td>
      <td>${deleteButton}</td>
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

document.getElementById("loginForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const formData = new FormData(e.target);
  const username = formData.get("username");
  const password = formData.get("password");

  try {
    await login(username, password);
    e.target.reset();
    showMainSection();
    await refreshAll();
  } catch (err) {
    alert("登录失败：" + err.message);
  }
});

document.getElementById("logoutBtn").addEventListener("click", async () => {
  try {
    await logout();
  } catch (err) {
    alert("退出失败：" + err.message);
  }
});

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

checkLoginStatus().catch((err) => {
  console.error("检查登录状态失败:", err);
  showLoginSection();
});
