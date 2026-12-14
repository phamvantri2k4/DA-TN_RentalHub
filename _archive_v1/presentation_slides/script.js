/* ============================================================
   RentalHub deck controller
   - Điều hướng: ArrowLeft / ArrowRight / Space / PageUp / PageDown / Home / End
   - Toàn màn hình: F   ·   In: Ctrl+P
   - Thanh tiến trình + tự co giãn theo khung nhìn
   ============================================================ */
(function () {
  "use strict";

  var deck = document.getElementById("deck");
  var slides = Array.prototype.slice.call(document.querySelectorAll(".slide"));
  var bar = document.getElementById("progressBar");
  var index = 0;

  function fit() {
    var vw = window.innerWidth;
    var vh = window.innerHeight;
    var scale = Math.min(vw / 1920, vh / 1080);
    deck.style.transform = "scale(" + scale + ")";
    document.body.style.height = vh + "px";
  }

  function show(i) {
    index = Math.max(0, Math.min(slides.length - 1, i));
    slides.forEach(function (slide, n) {
      slide.classList.toggle("is-active", n === index);
    });
    if (bar) {
      bar.style.width = ((index + 1) / slides.length) * 100 + "%";
    }
    if (location.hash !== "#" + (index + 1)) {
      history.replaceState(null, "", "#" + (index + 1));
    }
  }

  function next() { show(index + 1); }
  function prev() { show(index - 1); }

  function toggleFullscreen() {
    if (!document.fullscreenElement) {
      (document.documentElement.requestFullscreen ||
        document.documentElement.webkitRequestFullscreen).call(document.documentElement);
    } else {
      (document.exitFullscreen || document.webkitExitFullscreen).call(document);
    }
  }

  document.addEventListener("keydown", function (e) {
    switch (e.key) {
      case "ArrowRight":
      case "ArrowDown":
      case "PageDown":
      case " ":
        e.preventDefault();
        next();
        break;
      case "ArrowLeft":
      case "ArrowUp":
      case "PageUp":
        e.preventDefault();
        prev();
        break;
      case "Home":
        e.preventDefault();
        show(0);
        break;
      case "End":
        e.preventDefault();
        show(slides.length - 1);
        break;
      case "f":
      case "F":
        e.preventDefault();
        toggleFullscreen();
        break;
      default:
        break;
    }
  });

  document.addEventListener("click", function (e) {
    if (e.target.closest("a, button")) return;
    if (e.clientX > window.innerWidth * 0.6) next();
    else if (e.clientX < window.innerWidth * 0.4) prev();
  });

  window.addEventListener("resize", fit);
  window.addEventListener("hashchange", function () {
    var n = parseInt(location.hash.replace("#", ""), 10);
    if (!isNaN(n)) show(n - 1);
  });

  var initial = parseInt(location.hash.replace("#", ""), 10);
  fit();
  show(isNaN(initial) ? 0 : initial - 1);

  /* API dùng cho script render (Playwright) */
  window.__deck = {
    show: show,
    fit: fit,
    count: slides.length,
    current: function () { return index; }
  };
})();
