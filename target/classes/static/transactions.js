(() => {
  const list = document.getElementById("transactionList"), summary = document.getElementById("transactionSummary"), message = document.getElementById("transactionMessage");
  const esc = value => String(value ?? "").replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
  const rupees = value => "₹" + Number(value || 0).toLocaleString("en-IN", {maximumFractionDigits:2});
  const dateText = value => { if (!value) return "—"; const d = new Date(value); return Number.isNaN(d.getTime()) ? String(value) : d.toLocaleString("en-IN"); };
  async function load() {
    list.innerHTML = '<div class="empty">Loading transactions…</div>'; message.textContent = "";
    try {
      const response = await fetch("/api/transactions", {credentials:"same-origin"}), data = await response.json().catch(() => ({}));
      if (response.status === 401) { location.href = "/login.html?next=transactions"; return; }
      if (response.status === 403) { const who = await fetch("/api/auth/me", {credentials:"same-origin"}).then(r=>r.json()).catch(()=>({})); if (who.role === "ADMIN") { location.href="/admin.html"; return; } }
      if (!response.ok) throw new Error(data.error || "Could not load transactions.");
      const records = Array.isArray(data) ? data : [], purchases = records.filter(x => x.transaction_type === "Purchase"), sales = records.filter(x => x.transaction_type === "Sale");
      summary.innerHTML = `<div><b>${purchases.length}</b><span>Books purchased</span></div><div><b>${sales.length}</b><span>Books sold</span></div><div><b>${rupees(purchases.reduce((a,x)=>a+Number(x.item_price||0),0))}</b><span>Purchase total</span></div><div><b>${rupees(sales.reduce((a,x)=>a+Number(x.item_price||0),0))}</b><span>Sales total</span></div>`;
      if (!records.length) { list.innerHTML = '<div class="empty">No transactions yet. Buy or sell a book to see its record here.</div>'; return; }
      list.innerHTML = records.map(x => {
        const sale = x.transaction_type === "Sale", payText = x.payment_status === "CONFIRMED_BY_SELLER" ? "Seller confirmed receipt (not independently verified by ExamNest)" : x.payment_status === "NOT_DUE" ? "Not due / cancelled" : "Pending — settle directly with seller";
        return `<article class="txn-card"><div class="txn-title"><div><span class="lab">${sale ? "Sale" : "Purchase"}</span><h3>${esc(x.book_title)}</h3><p class="sm">Order ${esc(x.order_code)} · ${esc(dateText(x.created_at))}</p></div><span class="pill">${esc(x.status)}</span></div><div class="txn-meta"><div><small>Amount for this book</small><b>${rupees(x.item_price)}</b></div><div><small>Payment method</small><b>${esc(x.payment_method || "—")}</b></div><div><small>${sale ? "Buyer" : "Seller"}</small><b>${esc(sale ? (x.buyer_name || "Buyer") : (x.seller_name || "Seller"))}</b></div><div><small>${sale ? "Buyer contact" : "Seller contact"}</small><b>${esc(sale ? (x.buyer_phone || "Not available") : (x.seller_phone || "Not available"))}</b></div><div><small>Payment status</small><b>${esc(payText)}</b></div><div><small>Order total</small><b>${rupees(x.order_total)}</b></div></div></article>`;
      }).join("");
    } catch (error) { message.textContent = error.message; list.innerHTML = '<div class="empty">Could not load transactions. Ensure the Java app and MySQL are running, then refresh.</div>'; }
  }
  document.getElementById("refreshTransactions").addEventListener("click", load); load();
})();
