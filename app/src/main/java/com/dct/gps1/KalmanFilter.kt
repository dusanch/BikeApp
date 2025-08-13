package com.dct.gps1

/**
 * Jednoduchá implementácia 1D Kalmanovho filtra.
 * @param R Šum procesu (process noise): Ako veľmi dôverujeme predikcii modelu. Nižšia hodnota = väčšia dôvera.
 * @param Q Šum merania (measurement noise): Ako veľmi dôverujeme dátam zo senzora. Vyššia hodnota = menšia dôvera.
 */
class KalmanFilter(private val R: Float, private val Q: Float) {

    private var A = 1f // Faktor pre predikciu stavu
    private var B = 0f // Faktor pre riadiaci vstup (nepoužívame)
    private var C = 1f // Faktor pre meranie

    private var x: Float? = null // odhadovaný stav (naša filtrovaná rýchlosť)
    private var cov: Float = 0f // kovariancia odhadu

    /**
     * Vyfiltruje novú nameranú hodnotu.
     * @param measurement Nová hodnota zo senzora (napr. rýchlosť z GPS).
     * @return Vyhladená (filtrovaná) hodnota.
     */
    fun filter(measurement: Float): Float {
        if (x == null) {
            // Inicializácia pri prvom meraní
            x = measurement
            cov = Q
        } else {
            // --- Krok Predikcie ---
            val predX = A * x!!
            val predCov = A * cov * A + R

            // --- Krok Korekcie ---
            val K = C * predCov / (C * predCov * C + Q) // Kalman gain
            x = predX + K * (measurement - C * predX)
            cov = (1 - K * C) * predCov
        }
        return x!!
    }

    /**
     * Resetuje filter do počiatočného stavu.
     * Použijeme, keď napr. zastavíme, aby filter "nezamrzol" na poslednej rýchlosti.
     */
    fun reset() {
        x = null
    }
}