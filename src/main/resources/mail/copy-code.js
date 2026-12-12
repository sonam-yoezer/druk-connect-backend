"use strict";
(() => {
  const code = window.location.hash.slice(1);
  const input = document.getElementById("code");
  const button = document.getElementById("copy");
  const status = document.getElementById("copy-status");
  // Fragments are not sent to the server. Remove the code from the visible URL and history entry.
  window.history.replaceState(null, "", window.location.pathname);
  if (!/^[0-9]{4,10}$/.test(code)) {
    input.hidden = true;
    button.hidden = true;
    status.textContent = "No valid code was supplied. Open the Copy code link in your verification email.";
    return;
  }
  input.value = code;
  button.disabled = false;
  status.textContent = "Select Copy code below, or select and copy the code manually.";
  input.addEventListener("click", () => input.select());
  button.addEventListener("click", async () => {
    try {
      await navigator.clipboard.writeText(code);
      status.textContent = "Code copied. Return to your verification page and paste it.";
      button.textContent = "Copy again";
    } catch {
      input.focus();
      input.select();
      status.textContent = "Clipboard access is unavailable in this browser. Your code is selected: press Copy or Ctrl/Cmd+C.";
    }
  });
})();
