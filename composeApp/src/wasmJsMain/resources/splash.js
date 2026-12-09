// Hide the splash once the app has drawn its canvas (or after 30s as a fallback).
// Kept in its own file so the page needs no inline script and can run under a
// strict Content-Security-Policy.
(function () {
    var s = document.getElementById("splash");
    if (!s) return;
    function hide() { s.style.opacity = "0"; setTimeout(function () { s.remove(); }, 300); }
    var t = setInterval(function () {
        if (document.querySelector("canvas")) { clearInterval(t); setTimeout(hide, 400); }
    }, 100);
    setTimeout(function () { clearInterval(t); if (s.parentNode) hide(); }, 30000);
})();
