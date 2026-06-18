// Mobile sidebar drawer
(function () {
    const toggle = document.getElementById('drawerToggle');
    const close = document.getElementById('sidebarClose');
    const sidebar = document.getElementById('sidebar');
    const overlay = document.getElementById('sidebarOverlay');

    function open() {
        sidebar && sidebar.classList.add('open');
        overlay && overlay.classList.add('open');
        document.body.style.overflow = 'hidden';
    }

    function closeDrawer() {
        sidebar && sidebar.classList.remove('open');
        overlay && overlay.classList.remove('open');
        document.body.style.overflow = '';
    }

    toggle && toggle.addEventListener('click', open);
    close && close.addEventListener('click', closeDrawer);
    overlay && overlay.addEventListener('click', closeDrawer);

    document.addEventListener('keydown', function (e) {
        if (e.key === 'Escape') closeDrawer();
    });

    // Auto-close on nav link tap (mobile)
    sidebar && sidebar.querySelectorAll('a').forEach(function (a) {
        a.addEventListener('click', closeDrawer);
    });
})();
