(() => {
  const form = document.getElementById("authPageForm");
  const mode = document.body.dataset.authPage;
  const message = document.getElementById("pageMessage");
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    message.className = "page-error"; message.textContent = "";
    const data = Object.fromEntries(new FormData(form));
    if (mode === "register" && data.password !== data.confirmPassword) { message.textContent = "Passwords do not match."; return; }
    if (mode === "register") delete data.confirmPassword;
    const button = document.getElementById("submitAuth"); button.disabled = true; button.textContent = mode === "register" ? "Creating account…" : "Logging in…";
    try {
      const response = await fetch(`/api/auth/${mode === "register" ? "signup" : "login"}`, {method:"POST",credentials:"same-origin",headers:{"Content-Type":"application/json","X-ExamNest-Request":"1"},body:JSON.stringify(data)});
      const result = await response.json().catch(() => ({})); if (!response.ok) throw new Error(result.error || "Request failed. Please try again.");
      message.className = "page-success"; message.textContent = mode === "register" ? "Account created. Opening ExamNest…" : "Login successful. Opening ExamNest…";
      const next = new URLSearchParams(location.search).get("next"); location.href = result.role === "ADMIN" ? "/admin.html" : next === "transactions" ? "/transactions.html" : next === "dashboard" ? "/dashboard.html" : next === "admin" ? "/admin.html" : "/";
    } catch (error) { message.textContent = error.message; }
    finally { button.disabled = false; button.textContent = mode === "register" ? "Create account" : "Login"; }
  });
})();
