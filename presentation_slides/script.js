/* RentalHub — bộ slide bảo vệ đồ án
   Điều hướng bàn phím, thanh tiến trình, toàn màn hình, hỗ trợ in 16:9. */
(function () {
  "use strict";

  var slides = Array.prototype.slice.call(document.querySelectorAll(".slide"));
  var total = slides.length;
  var bar = document.querySelector(".progress__bar");
  var deck = document.querySelector(".deck");
  var current = 0;

  function render() {
    for (var i = 0; i < total; i++) {
      slides[i].classList.toggle("is-active", i === current);
    }
    if (bar) bar.style.width = (((current + 1) / total) * 100).toFixed(2) + "%";
    document.documentElement.setAttribute("data-slide", String(current + 1));
  }

  function goTo(i) {
    current = Math.max(0, Math.min(total - 1, i));
    render();
  }
  function next() { goTo(current + 1); }
  function prev() { goTo(current - 1); }

  function fit() {
    if (!deck) return;
    var s = Math.min(window.innerWidth / 1920, window.innerHeight / 1080);
    deck.style.transform = "scale(" + s + ")";
  }

  function toggleFullscreen() {
    if (!document.fullscreenElement) {
      (document.documentElement.requestFullscreen || function () {}).call(document.documentElement);
    } else {
      (document.exitFullscreen || function () {}).call(document);
    }
  }

  window.addEventListener("resize", fit);

  window.addEventListener("keydown", function (e) {
    var k = e.key;
    if (k === "ArrowRight" || k === "ArrowDown" || k === "PageDown" || k === " ") {
      e.preventDefault(); next();
    } else if (k === "ArrowLeft" || k === "ArrowUp" || k === "PageUp") {
      e.preventDefault(); prev();
    } else if (k === "Home") {
      e.preventDefault(); goTo(0);
    } else if (k === "End") {
      e.preventDefault(); goTo(total - 1);
    } else if (k === "f" || k === "F") {
      e.preventDefault(); toggleFullscreen();
    }
  });

  fit();
  render();

  window.__deck = {
    total: total,
    goTo: goTo,
    next: next,
    prev: prev,
    fit: fit,
    current: function () { return current; },
    slides: slides
  };
})();
