package com.jostin.launcher;

// Lo que expone ShellService (corre como «shell» dentro de Shizuku)
interface IShell {
    // Shizuku lo llama para cerrar el servicio; el número es el que pide su API
    void destroy() = 16777114;

    // Corre un comando con sh -c; regresa «código\nsalida»
    String run(String cmd) = 1;

    // Crea (o reemplaza) y prende un FabricatedOverlay sobre «android». spec = "recurso=AARRGGBB;…"
    // Regresa "ok N" o el error
    String fabricate(String name, String spec) = 2;

    // Lo quita por completo (los colores regresan a los de Android)
    String unfabricate(String name) = 3;

    // Bloquea partes de la barra de Android (flags de StatusBarManager; 0 = quitar todo).
    // El bloqueo queda amarrado a «token», que vive en el launcher: si Jostin se cierra o truena,
    // Android lo quita solo.
    String statusBar(IBinder token, int flags) = 4;

    // Luces HiLight (Pixel 11 Pro): un color AARRGGBB por segmento del aro; lista vacía = apagar y soltar.
    // La sesión queda amarrada a «token» (vive en el launcher): si Jostin se cierra, Android las apaga solo.
    String lights(IBinder token, in int[] colors) = 5;
}
