# Motor de predicción de MIA

> **Estado:** diseño v0.1 (28-dic-2026). Documento de arquitectura. Todavía no hay código.
> **Ámbito:** predicción local, en el dispositivo, en Kotlin puro y sin dependencias externas, de: inicio de la próxima regla, duración del sangrado, ovulación estimada y ventana fértil estimada.
> **Aviso obligatorio:** MIA **no es un método anticonceptivo** ni una herramienta de diagnóstico. Las fechas son estimaciones estadísticas pensadas para organizarse y conocer el propio cuerpo. Cualquier texto de la app que muestre la ventana fértil debe incluir este aviso (ver §11).

---

## 1. Requisitos de diseño

| Requisito | Decisión |
|---|---|
| Aprender de la propia persona («más datos, más exactitud») | Modelo bayesiano: un *prior* poblacional sacado de la literatura se actualiza con los ciclos propios (encogimiento o *shrinkage*). El intervalo se estrecha a medida que se acumulan ciclos. |
| Local y privado | Todo el cálculo ocurre en el dispositivo. No hay red, ni telemetría, ni entrenamiento centralizado. |
| Kotlin puro y ligero | Coste O(n) por recálculo, con n ≤ ~500 ciclos. Solo aritmética `Double`. Sin ML pesado ni librerías nativas. Los cuantiles de la t de Student se toman de una tabla (§4.4). |
| Explicable | Cada predicción incluye un objeto `Explicacion`: ciclos usados, ciclos excluidos y su motivo, peso del *prior*, n efectivo y fuente de la ovulación (calendario, temperatura o LH). |
| Determinista y testeable | Es una función pura `predecir(historial, perfil, hoy)`. Sin aleatoriedad en producción. Los generadores sintéticos usan semilla fija. |
| Incertidumbre honesta | Siempre se da un intervalo (80 % y 95 %), nunca solo una fecha. El intervalo se calibra con métricas de cobertura (§9). |

---

## 2. Datos de entrada y definiciones

- **Inicio de regla** `S_j`: primer día de sangrado (no manchado) del episodio *j*. Lo marca la persona o se infiere del primer día con `flujo ≥ leve` tras ≥ 10 días sin sangrado.
- **Longitud de ciclo** `L_j = S_{j+1} − S_j`, en días. Es la variable principal.
- **Duración del sangrado** `D_j`: días consecutivos con flujo, tolerando 1 día de hueco.
- **Fase lútea** `F_j = S_{j+1} − O_j`, donde `O_j` es el día de ovulación *confirmado* (solo existe si hay temperatura basal o LH, §7).
- **Contexto** (`perfil`): fecha de nacimiento (o rango de edad), estado (`NORMAL`, `EMBARAZO`, `POSPARTO`, `LACTANCIA`, `ANTICONCEPCION_HORMONAL`, `TRAS_ANTICONCEPCION`, `PERIMENOPAUSIA`) y la marca opcional `SOP_DIAGNOSTICADO` (indicada por la usuaria, nunca inferida como diagnóstico).

Cada ciclo guarda una etiqueta de calidad: `VALIDO`, `ATIPICO` (se usa, pero con menos peso), `SOSPECHA_OLVIDO` (no se usa hasta que la usuaria confirme), `EXCLUIDO_CONTEXTO` (embarazo, anticoncepción hormonal…) o `EN_CURSO` (ciclo abierto, censurado a la derecha).

---

## 3. Cifras de referencia (*priors*) verificadas en la literatura

| Magnitud | Valor usado | Fuente |
|---|---|---|
| Longitud media de ciclo | 29,3 días (612 613 ciclos ovulatorios, 124 648 usuarias); solo ~13 % de los ciclos dura exactamente 28 días | Bull et al., 2019 [1] |
| Fase folicular media | 16,9 días (IC 95 %: 10–30) | Bull et al., 2019 [1] |
| Fase lútea media | 12,4 días (IC 95 %: 7–17) | Bull et al., 2019 [1] |
| Efecto de la edad | La fase folicular se acorta con la edad (~3,2 días entre la cohorte más joven y la mayor); la lútea apenas cambia | Bull et al., 2019 [1] |
| Frecuencia normal (adulta) | 24–38 días | FIGO AUB System 1, Munro et al., 2018 [4] |
| Regularidad normal | Diferencia entre el ciclo más corto y el más largo de 12 meses ≤ 7–9 días según la edad (≤ 7 de 26 a 41 años; ≤ 9 de 18 a 25 y de 42 a 45) | Munro et al., 2018 [4]. *Comprobar los cortes exactos en la tabla de System 1 antes de fijarlos en código.* |
| Duración normal del sangrado | ≤ 8 días | Munro et al., 2018 [4] |
| Adolescencia (1–3 años tras la menarquia) | 21–45 días se considera dentro de lo esperable | ACOG CO 651 [7] |
| Ventana fértil | 6 días que terminan el día de la ovulación | Wilcox et al., 1995 [2] |
| Variabilidad de la ventana | Incluso con ciclos regulares, solo ~30 % de las mujeres tiene la ventana fértil entera entre los días 10 y 17 | Wilcox et al., 2000 [3] |
| LH → ovulación | La ovulación ocurre de media ~24–36 h después del inicio del pico de LH | WHO Task Force, 1980 [12]; revisión de Su et al., 2017 [13] |
| Posparto sin lactancia | Primera ovulación de media entre los días 45 y 94 (según el estudio); la mayoría no ovula antes de 6 semanas, aunque algunas sí | Jackson y Glasier, 2011 [8] |
| SOP (criterio de ciclo irregular en adultas) | Ciclos < 21 o > 35 días, o < 8 ciclos al año, pasados > 3 años de la menarquia | Guía internacional SOP 2023, Teede et al. [6] |
| Perimenopausia temprana | Diferencia persistente ≥ 7 días entre ciclos consecutivos | STRAW+10, Harlow et al., 2012 [5] |
| Perimenopausia tardía | Amenorrea ≥ 60 días | STRAW+10 [5] |
| Retorno de la fertilidad tras la anticoncepción | Rápido tras métodos orales o DIU; retraso de varios meses tras acetato de medroxiprogesterona inyectable | Mansour et al., 2011 [18]; Girum y Wasie, 2018 [19] |

> Las cifras de Bull et al. salen de usuarias de Natural Cycles (estudio financiado por la empresa) y de ciclos ovulatorios detectados por temperatura. Es posible un sesgo de selección: sirven como *prior*, no como verdad individual.

---

## 4. Modelo principal: longitud de ciclo

### 4.1 Por qué este modelo

Se han valorado cuatro alternativas:

1. **Media de los últimos N ciclos** (lo que hacen muchas apps). Simple, pero no da incertidumbre, se rompe con valores atípicos y no tiene arranque en frío.
2. **Modelos de serie temporal (ARIMA o redes recurrentes).** Necesitan muchos datos, cuesta explicarlos y apenas mejoran: la autocorrelación entre ciclos consecutivos es débil en la mayoría de las personas.
3. **Generativo con ciclos saltados (Li et al., 2021 [9]; Urteaga et al., 2021 [10]).** Entrenado con más de 2 millones de ciclos de una app comercial. Modela explícitamente los olvidos de registro. Es el estado del arte, pero necesita el *fit* poblacional en servidor.
4. **Elegido: Normal–Inversa-Gamma (NIG) conjugado con pesos por recencia, más una capa de mezcla para los olvidos inspirada en [9].** Tiene forma cerrada, es instantáneo en el móvil, es explicable («tu media ponderada es X y tu variabilidad, Y») y ofrece una predictiva t de Student con colas pesadas.

Es «jerárquico» en sentido empírico: el nivel poblacional (hiperparámetros) se fija con la literatura (§3) y el nivel individual es el posterior de cada usuaria. No se comparten datos entre usuarias.

### 4.2 *Prior* (arranque en frío)

`L ~ Normal(μ, σ²)`, con `(μ, σ²) ~ NIG(μ₀, κ₀, α₀, β₀)`.

| Hiperparámetro | Valor | Justificación |
|---|---|---|
| μ₀ | 29,0 días | Redondeo de 29,3 [1]. Si la edad es ≥ 40, se usa 28,0 (folicular más corta [1]). Si hay < 3 años desde la menarquia, 30,0 y α₀ = 2 (más dispersión, [7]). |
| α₀, β₀ | 3 y 12,5 | E[σ²] = β₀/(α₀−1) = 6,25, es decir, una variabilidad intrapersonal *a priori* de ~2,5 días. |
| κ₀ | 0,6 | Equivale a 0,6 ciclos ficticios. Se eligió para que la predictiva *a priori* tenga una DE de ~3,3 días, cubriendo la heterogeneidad entre personas. |

Si la usuaria indica en el alta «mi ciclo suele durar X días», se usa μ₀ = X y κ₀ = 1,0: el *prior* se mueve, pero no se fija.

### 4.3 Actualización con pesos por recencia

Los ciclos más recientes pesan más, porque el ciclo cambia con la edad, el peso, el estrés o los fármacos:

```
w_j = 0.5 ^ (edad_j / h) · q_j
edad_j = número de ciclos posteriores al j (el último ciclo cerrado tiene edad 0)
h      = vida media, 12 ciclos por defecto (6 en perimenopausia o en el posparto)
q_j    = factor de calidad: 1 si VALIDO; 0,3 si ATIPICO; 0 si SOSPECHA_OLVIDO o EXCLUIDO_CONTEXTO
```

Estadísticos ponderados:

```
n_w  = Σ w_j
x̄_w  = Σ w_j L_j / n_w
S_w  = Σ w_j (L_j − x̄_w)²
```

Posterior NIG (Murphy, 2007 [17], con n sustituido por n_w):

```
κ_n = κ₀ + n_w
μ_n = (κ₀ μ₀ + n_w x̄_w) / κ_n
α_n = α₀ + n_w / 2
β_n = β₀ + S_w / 2 + κ₀ n_w (x̄_w − μ₀)² / (2 κ_n)
```

### 4.4 Predicción e intervalo

La predictiva posterior de la próxima longitud es una t de Student:

```
L* ~ t_{ν}(μ_n, s²)    con  ν = 2 α_n,   s² = β_n (κ_n + 1) / (α_n κ_n)
```

- Estimación puntual: `round(μ_n)`.
- Intervalo al 80 %: `[μ_n − t_{0.90,ν}·s , μ_n + t_{0.90,ν}·s]`. El de 95 % usa `t_{0.975,ν}`.
- Fechas: `S_último + floor(límite_inf)` y `S_último + ceil(límite_sup)`. Se redondea hacia fuera para no prometer más precisión de la que hay.
- Los cuantiles de t se toman de una tabla para ν = 1…60 (interpolación lineal; ν puede no ser entero al haber pesos), y de la normal para ν > 60 (1,2816 y 1,9600). La tabla se genera una vez y se verifica en un test contra valores de referencia.

**Ciclo en curso (censura a la derecha):** si hoy ya han pasado `d` días desde `S_último` y `d > límite_inf`, se condiciona la t a `L* > d` (t truncada). La nueva estimación puntual es la mediana condicionada, y se avisa de «retraso respecto a tu patrón» si `d > límite_sup_95`.

**Varios ciclos por delante** (calendario a 3–6 meses): la suma de k ciclos se aproxima con `t_ν(k·μ_n, s²_k)`, donde `s²_k = k·σ̂² + k²·Var(μ)`, `σ̂² = β_n/(α_n−1)` y `Var(μ) = β_n/((α_n−1)κ_n)`. Los ciclos lejanos se muestran con intervalos claramente más anchos.

### 4.5 Convergencia: «más datos, más exactitud»

Valores calculados con el *prior* de §4.2 (servirán como casos de prueba, §10):

| Historial | n_w | μ_n | s | ν | IC 80 % (días) | IC 95 % (días) |
|---|---|---|---|---|---|---|
| Ninguno (arranque en frío) | 0 | 29,00 | 3,333 | 6 | 24,2 – 33,8 | 20,8 – 37,2 |
| 28, 29, 30, 28, 29 (sin pesos) | 5 | 28,82 | 1,727 | 11 | 26,5 – 31,2 | 25,0 – 32,6 |
| 27, 28, 28, 29, 28, 27, 28, 29, 28, 28, 27, 28 (sin pesos) | 12 | 27,97 | 1,354 | 18 | 26,2 – 29,8 | 25,1 – 30,8 |
| El mismo historial de 12 ciclos con h = 6 | 6,87 | 27,99 | 1,579 | 12,9 | 25,9 – 30,1 | 24,6 – 31,4 |

La última fila muestra el compromiso que introduce la vida media: reaccionar antes a los cambios a costa de un intervalo algo más ancho. `h` es configurable, y el ajuste fino se hará con la evaluación de §9.

### 4.6 Duración del sangrado

Es el mismo esquema NIG aplicado a `D_j`, con el *prior* μ₀ = 5, κ₀ = 1, α₀ = 3 y β₀ = 4 (DE *a priori* de ~1,4 días). Se avisa (sin diagnosticar) si `D_j > 8` días [4].

---

## 5. Ciclos atípicos y olvidos de registro

### 5.1 Olvido de registro: un ciclo que en realidad son dos

Si la usuaria no registra una regla, el sistema ve un ciclo de longitud ≈ L₁ + L₂. Li et al. [9] lo modelan como `L_obs = Σ_{i=1..k} L_i`, con `k ~ Geométrica truncada`. En el dispositivo se usa una versión discreta y barata:

```
Para k ∈ {1, 2, 3}:
   media_k = k · μ_n
   var_k   = k · σ̂² + k² · Var(μ)
   logV_k  = log t_ν(L_obs ; media_k, var_k) + log π_k
π_1 = 0.90, π_2 = 0.08, π_3 = 0.02   (prior de olvido, ajustable)
post_k = softmax(logV_k)
Si argmax_k ≥ 2 y post_k ≥ 0.8  → etiqueta SOSPECHA_OLVIDO
```

UX: «Este ciclo de 58 días parece el doble de lo habitual. ¿Olvidaste registrar una regla hacia el día X?». Se propone la fecha `S_j + round(L_obs/k)`. Si la usuaria confirma, se divide el ciclo; si lo niega, pasa a `ATIPICO` (q = 0,3). Mientras no responde, el ciclo no entra en el ajuste (q = 0).

Requisito: solo se evalúa con al menos 3 ciclos válidos. Antes de eso, `μ_n` todavía es esencialmente el *prior* y la sospecha no es fiable. Entonces solo se marca la sospecha si `L_obs > 50`.

### 5.2 Ciclos atípicos (no explicados por olvido)

Se usa una puntuación robusta sobre los últimos ≤ 12 ciclos válidos:

```
z_j = (L_j − mediana) / (1.4826 · MAD)        (MAD mínimo = 1 día)
|z_j| > 3,5  o  L_j < 15  o  L_j > 90         → ATIPICO (q = 0,3)
```

No se descarta del todo: si los «atípicos» se repiten (≥ 3 de los últimos 6), es que el patrón ha cambiado. En ese caso se reetiquetan como `VALIDO` y se reduce `h` a la mitad durante 6 ciclos, para que el modelo se adapte.

### 5.3 Episodios de sangrado que no son reglas

Un sangrado de ≤ 2 días con flujo `manchado` a mitad de ciclo se trata como manchado intermenstrual y no abre un ciclo nuevo. Si dos «inicios» están a menos de 10 días, se pide a la usuaria que confirme cuál es el bueno.

---

## 6. Estados fisiológicos especiales

| Estado | Comportamiento del motor | Mensaje a la usuaria |
|---|---|---|
| **Embarazo** | Se suspenden las predicciones de regla y de fertilidad. Se muestran las semanas de gestación desde la FUR (fecha probable de parto = FUR + 280 días, regla de Naegele; la ecografía manda). Los ciclos del periodo quedan `EXCLUIDO_CONTEXTO`. | «Predicciones en pausa durante el embarazo». |
| **Posparto o lactancia** | Arranque semifrío: se recupera el posterior previo al embarazo, pero se ensancha (κ y n_w multiplicados por 0,25), con h = 6. Sin predicción de ovulación hasta 2 ciclos completos tras el parto. La lactancia retrasa la vuelta de la menstruación de forma muy variable: no se predice la primera regla y solo se recuerda que puede volver. La ovulación puede preceder a la primera regla [8]. | «Tu ciclo se está reajustando. Las estimaciones serán poco precisas durante unos meses». |
| **Anticoncepción hormonal** (píldora, anillo, parche, implante, DIU hormonal, inyectable) | Los sangrados por deprivación **no son ciclos ovulatorios**. Se registran (para el seguimiento de síntomas), pero se excluyen del modelo. Si es una pauta combinada con descanso, el sangrado se «predice» con la propia pauta (calendario fijo) y no con el modelo. Sin ventana fértil. | «Con anticoncepción hormonal no se calcula ovulación». |
| **Tras dejar la anticoncepción** | Estado `TRAS_ANTICONCEPCION` durante 3 ciclos: h = 6, intervalo × 1,5 y aviso de posible irregularidad. Con el inyectable, la vuelta puede tardar meses [18]. | «Es normal que los primeros ciclos sean irregulares». |
| **Perimenopausia** (indicada por la usuaria o sugerida si edad ≥ 40 y criterio STRAW+10 [5]) | h = 6, `α₀` reducido (más colas), sin estimación de ovulación por calendario (solo con temperatura o LH). Ante una amenorrea ≥ 60 días se informa, sin alarmismo, de que encaja con la transición tardía [5]. | Información, nunca diagnóstico. |
| **SOP** (marca de la usuaria) | Predictiva más ancha: `α₀ = 2` y el mismo β₀. h = 6. La ovulación por calendario se muestra con el rótulo «muy incierta» o se oculta (por defecto, oculta). Se priorizan la temperatura y la LH. Los tests de LH pueden dar falsos positivos en el SOP (LH basal elevada) [13]: exigir patrón de subida y bajada, no un único positivo. | Sugerencia de seguimiento médico si hay ciclos > 35 días repetidos [6]. |
| **Adolescencia** (< 3 años desde la menarquia) | μ₀ = 30, α₀ = 2 y rango de normalidad de 21–45 días [7]. | — |

**Alertas informativas** (nunca diagnósticas; siempre con «consulta a un profesional si te preocupa»):

- 3 o más ciclos fuera de 24–38 días entre los últimos 6 [4].
- Variación entre el más corto y el más largo de 12 meses mayor que el umbral FIGO por edad [4].
- Sin regla durante más de 90 días sin embarazo ni anticoncepción registrados.
- Sangrado de más de 8 días [4].

---

## 7. Señales opcionales: temperatura basal y LH

Sin estas señales, la ovulación es una estimación de calendario. Con ellas, pasa a ser una estimación «confirmada» y personaliza la fase lútea.

### 7.1 Ovulación por calendario (por defecto)

```
O* = S_último + L* − F*
F* ~ posterior NIG de la fase lútea: prior μ₀ = 12,4, κ₀ = 1, α₀ = 3, β₀ = 8   (DE ~2 días [1])
Ventana fértil estimada = [O* − 5, O*]     (6 días, Wilcox 1995 [2])
```

La incertidumbre de O* combina la de L* y la de F* (suma de varianzas). La ventana se dibuja con bordes difusos y su ancho real se muestra con el IC 80 %. Por defecto, **la ventana fértil no se muestra con las etiquetas «día seguro» ni «sin riesgo»** (ver §11).

### 7.2 Temperatura basal (TB)

- Entrada: una temperatura diaria al despertar (0,01 °C), con marcas de «dormí mal», «enferma» o «alcohol»; los días marcados se excluyen.
- Detección del cambio térmico con la regla «3 sobre 6», habitual en los métodos sintotérmicos [22]: tres temperaturas consecutivas por encima de la máxima de los 6 días anteriores, la tercera al menos 0,2 °C por encima. Así se confirma la ovulación **a posteriori**, nunca por anticipado [13].
- `O_j` = último día bajo antes de la subida (± 1 día).
- Cada ciclo con `O_j` confirmado aporta `F_j = S_{j+1} − O_j` al posterior de la fase lútea. Fases lúteas < 10 días se marcan como informativas (posible fase lútea corta), sin diagnóstico.
- Sustituir el patrón por un modelo de dos niveles (*change-point* bayesiano) queda como mejora futura. La regla 3/6 basta para la v1 y es explicable.

### 7.3 Test de LH

- Entrada: resultado (negativo, positivo o pico) y la hora.
- `O_j` ≈ día del primer positivo + 1 (ovulación ~24–36 h después del inicio del pico [12]).
- Si la temperatura también confirma, se usa la TB para la fase lútea y la LH para afinar O dentro del intervalo de ±1 día que deja la TB.
- SOP: se requieren negativo, positivo y negativo dentro de ≤ 4 días. Varios positivos dispersos se ignoran para O.

### 7.4 Jerarquía de fuentes de ovulación

LH + TB > TB > LH > calendario. La `Explicacion` siempre indica la fuente.

---

## 8. Pseudocódigo (estilo Kotlin)

```kotlin
data class Nig(val mu: Double, val kappa: Double, val alpha: Double, val beta: Double)

data class Prediccion(
    val inicioPuntual: LocalDate,
    val ic80: ClosedRange<LocalDate>,
    val ic95: ClosedRange<LocalDate>,
    val ovulacion: Estimacion?,          // null si el estado lo impide
    val ventanaFertil: ClosedRange<LocalDate>?,
    val explicacion: Explicacion
)

fun posterior(prior: Nig, xs: List<Double>, ws: List<Double>): Nig {
    val n = ws.sum()
    if (n < 1e-9) return prior
    val xb = xs.zip(ws).sumOf { (x, w) -> w * x } / n
    val s  = xs.zip(ws).sumOf { (x, w) -> w * (x - xb) * (x - xb) }
    val kN = prior.kappa + n
    return Nig(
        mu    = (prior.kappa * prior.mu + n * xb) / kN,
        kappa = kN,
        alpha = prior.alpha + n / 2,
        beta  = prior.beta + s / 2 + prior.kappa * n * (xb - prior.mu).pow(2) / (2 * kN)
    )
}

fun predictiva(p: Nig): StudentT =
    StudentT(df = 2 * p.alpha, loc = p.mu,
             scale = sqrt(p.beta * (p.kappa + 1) / (p.alpha * p.kappa)))

fun predecir(historial: Historial, perfil: Perfil, hoy: LocalDate): Prediccion? {
    if (perfil.estado == EMBARAZO) return null                      // §6
    val ciclos = historial.ciclosCerrados()
        .map { etiquetar(it, historial, perfil) }                   // §5: olvido / atípico / contexto
    val prior  = priorPara(perfil)                                  // §4.2 y §6
    val h      = vidaMedia(perfil, ciclos)                          // 12, o 6 si hay cambio de patrón o estado
    val validos = ciclos.filter { it.q > 0 }
    val ws = validos.mapIndexed { i, c -> 0.5.pow((validos.size - 1 - i) / h) * c.q }
    val post = posterior(prior, validos.map { it.longitud.toDouble() }, ws)
    var t = predictiva(post)
    val d = daysBetween(historial.ultimoInicio, hoy)
    if (d > t.quantile(0.10)) t = t.truncadaInferior(d.toDouble())  // ciclo en curso (§4.4)
    val ovu = if (perfil.permiteOvulacion()) estimarOvulacion(historial, t, perfil) else null  // §7
    return construir(historial.ultimoInicio, t, ovu, Explicacion(prior, post, ciclos, h))
}

fun sospechaOlvido(lObs: Int, post: Nig): Pair<Int, Double> {
    val sigma2 = post.beta / (post.alpha - 1)
    val varMu  = sigma2 / post.kappa
    val pi = doubleArrayOf(0.90, 0.08, 0.02)
    val logs = (1..3).map { k ->
        val t = StudentT(2 * post.alpha, k * post.mu, sqrt(k * sigma2 + k * k * varMu))
        t.logPdf(lObs.toDouble()) + ln(pi[k - 1])
    }
    val p = softmax(logs)
    val k = p.indexOfMax() + 1
    return k to p[k - 1]                          // SOSPECHA_OLVIDO si k >= 2 y p >= 0.8
}

fun reglaTresSobreSeis(temps: List<Double?>): Int? {      // índice del primer día alto
    for (i in 6 until temps.size - 2) {
        val previos = temps.subList(i - 6, i).filterNotNull()
        if (previos.size < 5) continue
        val techo = previos.max()
        val a = temps[i]; val b = temps[i + 1]; val c = temps[i + 2]
        if (a != null && b != null && c != null &&
            a > techo && b > techo && c >= techo + 0.2) return i
    }
    return null
}
```

`StudentT.logPdf` usa `lnGamma` (aproximación de Lanczos, unas 15 líneas) y `quantile` usa la tabla de §4.4. Sin dependencias.

---

## 9. Evaluación

### 9.1 Métricas

| Métrica | Definición | Objetivo inicial |
|---|---|---|
| MAE del inicio de la próxima regla | \|fecha predicha − real\| en días, predicción hecha el día de inicio de la regla anterior | Mejor que la media de los últimos 3 ciclos y que el valor fijo de 28 días |
| Aciertos a ±1, ±2 y ±3 días | % de predicciones dentro de cada tolerancia | Reportar por tramos de n ciclos (0, 1–2, 3–5, 6–11, ≥ 12) |
| Cobertura del IC 80 % y del 95 % | % de ciclos reales dentro del intervalo | 75–85 % y 92–97 % (calibración) |
| Anchura media del intervalo (nitidez) | Días | Debe bajar con n (curva de aprendizaje) |
| CRPS | Puntuación propia que premia a la vez calibración y nitidez (Gneiting y Raftery, 2007 [21]) | Para comparar variantes (h, κ₀…) |
| Detección de olvidos | Precisión y exhaustividad de `SOSPECHA_OLVIDO` | Precisión ≥ 0,9 (cada pregunta molesta a la usuaria) |
| Error de ovulación (solo sintético o con LH/TB) | \|O* − O_real\| | Calendario frente a TB y frente a LH |

Protocolo: validación **progresiva en el tiempo** (*rolling origin*). Para cada usuaria y cada ciclo j ≥ 1 se predice con los ciclos < j. Nunca se usa información futura.

Las líneas base que hay que batir son tres: 28 días fijos, la media de los últimos 3 ciclos y la mediana de los últimos 6.

### 9.2 Datos sintéticos (fuente principal, licencia propia del repositorio)

Se usará un generador determinista (semilla fija), en Kotlin, en `src/test`, sin datos reales:

```
Para cada usuaria sintética u:
  μ_u ~ Normal(29.3, 2.5²)     σ_u ~ LogNormal(ln 2.0, 0.5)     (σ_u recortada a [0.5, 8])
  deriva: μ_u disminuye 0.05 días/ciclo a partir de los 35 años (fase folicular más corta [1])
  L_j = round(μ_u + σ_u · ε_j),  ε_j ~ t_5   (colas pesadas)
  con probabilidad 0.03 → ciclo atípico L ~ Uniforme(40, 70)
  con probabilidad 0.05 → olvido: fusionar L_j + L_{j+1}       (etiqueta de verdad conocida)
  F_j ~ Normal(12.4, 1.8²) recortada a [7, 17];  O_j = S_{j+1} − F_j     [1]
  TB: 36.4 + ruido N(0, 0.12²) antes de O_j; +0.3 °C después; 10 % de días vacíos
  LH: positivo el día O_j − 1 (80 %), O_j − 2 (20 %)
Perfiles: regular (60 %), irregular tipo SOP (σ_u ~ 6–10, μ_u ~ 35–45; 15 %),
          perimenopausia (σ_u creciente, saltos de 60+ días; 10 %), adolescente (15 %)
```

Los parámetros del generador se calibran para que reproduzcan las distribuciones publicadas [1], [11]. Esto es una limitación conocida: evaluar con datos generados por un modelo parecido al nuestro es optimista. Por eso se necesita también la evaluación con datos reales de §9.3.

### 9.3 Datos públicos reales (solo evaluación local, nunca incluidos en el repositorio ni en el APK)

| Conjunto | Contenido | Licencia y condiciones | Uso en MIA |
|---|---|---|---|
| **Fehring, «Menstrual Cycle Data»** (Marquette University, 2012) [15] | Ciclos con marcadores de fertilidad (pico de LH y moco) de un ensayo de planificación familiar natural | Sin licencia abierta estándar. La ficha indica que los datos están anonimizados y que las participantes aceptaron su reutilización. **Revisar las condiciones antes de usarlo y no redistribuirlo.** | Evaluación de la longitud y de la ovulación (LH) |
| **mcPHASES** (PhysioNet, v1.0.1) [16] | 42 personas, dos periodos de ~3 meses, hormonas, wearables y síntomas | **PhysioNet Credentialed Health Data License 1.5.0**: exige acreditación, formación en sujetos humanos y DUA; prohíbe la reidentificación; obliga a publicar el código de las publicaciones derivadas | Validar la temperatura, la LH y la fase lútea frente a hormonas. Los datos no salen del equipo de evaluación. |
| Datos de Clue, Natural Cycles o Apple Women's Health Study | Grandes cohortes | **No públicos** | Solo como referencia bibliográfica [1], [9], [11] |
| Copias en Kaggle u otros repositorios del conjunto de Fehring | — | Procedencia y licencia dudosas | **No usar** |

Los scripts de evaluación con datos reales quedan fuera del APK, en `tools/eval/`, y los datos se guardan en una ruta incluida en `.gitignore`.

---

## 10. Casos de prueba (JUnit, deterministas)

Tolerancia numérica: ±0,01 en μ y s, y ±0,05 días en los límites.

| # | Entrada | Resultado esperado |
|---|---|---|
| T1 | Historial vacío, perfil adulto | μ = 29,00; s = 3,333; ν = 6; IC80 = [24,2; 33,8]; IC95 = [20,8; 37,2]; `Explicacion.fuente = PRIOR` |
| T2 | 28, 29, 30, 28, 29; h = ∞ | μ = 28,82; s = 1,727; ν = 11; IC80 = [26,47; 31,18]; inicio puntual = S + 29 |
| T3 | 12 ciclos de §4.5; h = ∞ | μ = 27,97; s = 1,354; IC80 más estrecho que en T2 (la anchura baja con n) |
| T4 | Los mismos 12 ciclos con h = 6 | n_w = 6,87; μ = 27,99; s = 1,579 |
| T5 | 28, 29, 30, 28, 29 y después 58 | `sospechaOlvido` → k = 2, p ≥ 0,8; etiqueta `SOSPECHA_OLVIDO`; fecha propuesta = S + 29; el ciclo no altera μ_n |
| T6 | Igual que T5, y la usuaria niega el olvido | Etiqueta `ATIPICO`, q = 0,3; μ_n aumenta, pero menos de 2 días |
| T7 | Seis ciclos de 28 y luego tres de 40 | Los tres de 40 empiezan como `ATIPICO`; al tercero, cambio de patrón → reetiquetados `VALIDO` y h = 6; μ_n > 33 |
| T8 | Solo 2 ciclos válidos y después uno de 45 | No se marca olvido (n < 3 y L ≤ 50) |
| T9 | Estado `EMBARAZO` | `predecir` devuelve null para regla y fertilidad |
| T10 | Estado `ANTICONCEPCION_HORMONAL`, sangrados cada 28 días | Ciclos `EXCLUIDO_CONTEXTO`; `ovulacion == null` |
| T11 | Temperaturas 36,40 × 8 días y luego 36,55; 36,62; 36,70 | `reglaTresSobreSeis` devuelve el índice 8; O = día 7 |
| T12 | Temperaturas con picos aislados (36,4 / 36,7 / 36,4…) | null (no hay cambio sostenido) |
| T13 | Hoy = S + 35 con IC95 superior = S + 33 | t truncada en 35; aviso de retraso; la nueva fecha puntual es > S + 35 |
| T14 | Perfil SOP sin TB ni LH | Ventana fértil oculta; IC más ancho que el mismo historial sin SOP |
| T15 | Tabla de cuantiles t | t(0,90; 6) = 1,440; t(0,975; 11) = 2,201; t(0,90; 18) = 1,330; t(0,975; 18) = 2,101 |
| T16 | Propiedad (aleatoria con semilla) | Para todo historial, IC80 ⊂ IC95 e inicioPuntual ∈ IC80 |
| T17 | Regresión sintética | Con 2000 usuarias sintéticas, la cobertura del IC80 está entre 0,75 y 0,85 y el MAE es menor que el de la línea base «media de los últimos 3» |

---

## 11. Seguridad clínica y regulación

- **No es anticonceptivo.** Las apps que se presentan como anticonceptivas son productos sanitarios: Natural Cycles, por ejemplo, pasó una autorización *De Novo* de la FDA (DEN170052, 2018) y tiene marcado CE de clase IIb. Con el Reglamento (UE) 2017/745 (MDR, regla 11), un software que dé información para decisiones con fines de diagnóstico o de prevención sería producto sanitario. MIA se posiciona como una app de **bienestar y autoconocimiento**, así que:
  - Nada de textos como «días seguros», «sin riesgo de embarazo», «protección» o similares (habrá un test de cadenas en CI).
  - Aviso permanente junto a la ventana fértil: «Estimación estadística. No uses MIA para evitar o buscar un embarazo sin consejo profesional».
  - Las alertas informan y derivan («consulta a un profesional»); no diagnostican SOP, perimenopausia ni ninguna patología.
- **Privacidad:** el motor no hace E/S. Recibe y devuelve objetos en memoria, y la persistencia cifrada es responsabilidad de otra capa (ver los documentos de seguridad y normativa).
- **Trazabilidad:** cada `Prediccion` guarda la versión del algoritmo (`ALGO_VERSION = "0.1.0"`). Cambiar hiperparámetros es un cambio de versión, con una entrada en el CHANGELOG y la evaluación de §9 repetida.

---

## 12. Mejoras futuras (fuera de la v1)

1. Ajustar los hiperparámetros (κ₀, α₀, β₀, π_k, h) maximizando la verosimilitud o minimizando el CRPS con datos sintéticos y con mcPHASES.
2. Usar la distribución de Poisson generalizada para la longitud (mejor calibrada según [10]) como alternativa discreta a la t.
3. Detectar el cambio térmico con un modelo bayesiano de *change-point*.
4. Incorporar covariables, como el estrés o el sueño registrados, solo si mejoran el CRPS de forma demostrable.
5. Predecir síntomas por fase del ciclo (cf. Li et al., 2020 [11]).

---

## Referencias

1. Bull JR, Rowland SP, Scherwitzl EB, Scherwitzl R, Gemzell Danielsson K, Harper J. Real-world menstrual cycle characteristics of more than 600,000 menstrual cycles. *npj Digit Med.* 2019;2:83. doi:10.1038/s41746-019-0152-7. https://pmc.ncbi.nlm.nih.gov/articles/PMC6710244
2. Wilcox AJ, Weinberg CR, Baird DD. Timing of sexual intercourse in relation to ovulation. *N Engl J Med.* 1995;333:1517–1521. doi:10.1056/NEJM199512073332301
3. Wilcox AJ, Dunson D, Baird DD. The timing of the "fertile window" in the menstrual cycle: day specific estimates from a prospective study. *BMJ.* 2000;321:1259–1262. doi:10.1136/bmj.321.7271.1259
4. Munro MG, Critchley HOD, Fraser IS; FIGO Menstrual Disorders Committee. The two FIGO systems for normal and abnormal uterine bleeding symptoms and classification of causes of abnormal uterine bleeding in the reproductive years: 2018 revisions. *Int J Gynaecol Obstet.* 2018;143(3):393–408. doi:10.1002/ijgo.12666
5. Harlow SD, Gass M, Hall JE, et al. Executive summary of the Stages of Reproductive Aging Workshop + 10 (STRAW+10). *J Clin Endocrinol Metab.* 2012;97(4):1159–1168. doi:10.1210/jc.2011-3362
6. Teede HJ, Tay CT, Laven J, et al. Recommendations from the 2023 International Evidence-based Guideline for the Assessment and Management of Polycystic Ovary Syndrome. *Fertil Steril.* 2023;120(4):767–793. doi:10.1016/j.fertnstert.2023.07.025
7. ACOG Committee Opinion No. 651. Menstruation in girls and adolescents: using the menstrual cycle as a vital sign. *Obstet Gynecol.* 2015;126:e143–e146.
8. Jackson E, Glasier A. Return of ovulation and menses in postpartum nonlactating women: a systematic review. *Obstet Gynecol.* 2011;117(3):657–662. doi:10.1097/AOG.0b013e31820ce18c
9. Li K, Urteaga I, Shea A, Vitzthum VJ, Wiggins CH, Elhadad N. A generative, predictive model for menstrual cycle lengths that accounts for potential self-tracking artifacts in mobile health data. arXiv:2102.12439, 2021.
10. Urteaga I, Li K, Shea A, Vitzthum VJ, Wiggins CH, Elhadad N. A generative modeling approach to calibrated predictions: a use case on menstrual cycle length prediction. *Proc. Machine Learning for Healthcare, PMLR.* 2021;149. https://proceedings.mlr.press/v149/urteaga21a.html
11. Li K, Urteaga I, Wiggins CH, et al. Characterizing physiological and symptomatic variation in menstrual cycles using self-tracked mobile-health data. *npj Digit Med.* 2020;3:79. doi:10.1038/s41746-020-0269-8
12. World Health Organization Task Force on Methods for the Determination of the Fertile Period. Temporal relationships between ovulation and defined changes in the concentration of plasma estradiol-17β, luteinizing hormone, follicle-stimulating hormone, and progesterone. *Am J Obstet Gynecol.* 1980;138(4):383–390.
13. Su HW, Yi YC, Wei TY, Chang TC, Cheng CM. Detection of ovulation, a review of currently available methods. *Bioeng Transl Med.* 2017;2(3):238–246. doi:10.1002/btm2.10058
14. Fehring RJ, Schneider M, Raviele K. Variability in the phases of the menstrual cycle. *J Obstet Gynecol Neonatal Nurs.* 2006;35(3):376–384. doi:10.1111/j.1552-6909.2006.00051.x
15. Fehring RJ. Menstrual Cycle Data. Marquette University ePublications, 2012. https://epublications.marquette.edu/data_nfp/7
16. mcPHASES: physiological, hormonal and self-reported data for menstrual health (v1.0.1). PhysioNet. Credentialed Health Data License 1.5.0. https://physionet.org/content/mcphases/
17. Murphy KP. Conjugate Bayesian analysis of the Gaussian distribution. Nota técnica, 2007.
18. Mansour D, Gemzell-Danielsson K, Inki P, Jensen JT. Fertility after discontinuation of contraception: a comprehensive review of the literature. *Contraception.* 2011;84(5):465–477. doi:10.1016/j.contraception.2011.04.002
19. Girum T, Wasie A. Return of fertility after discontinuation of contraception: a systematic review and meta-analysis. *Contracept Reprod Med.* 2018;3:9.
20. Reglamento (UE) 2017/745 sobre los productos sanitarios (MDR), anexo VIII, regla 11. FDA, De Novo DEN170052 (Natural Cycles), 2018.
21. Gneiting T, Raftery AE. Strictly proper scoring rules, prediction, and estimation. *J Am Stat Assoc.* 2007;102(477):359–378.
22. Frank-Herrmann P, Heil J, Gnoth C, et al. The effectiveness of a fertility awareness based method to avoid pregnancy in relation to a couple's sexual behaviour during the fertile time: a prospective longitudinal study. *Hum Reprod.* 2007;22(5):1310–1319. (Referencia de las reglas sintotérmicas; MIA no aplica sus reglas anticonceptivas.)

> **Pendiente de verificar antes de codificar:** los cortes exactos de regularidad por edad en la tabla de FIGO 2018 [4] y las condiciones de uso concretas del conjunto de Fehring [15]. Las demás cifras de §3 se han contrastado con las fuentes citadas (búsqueda del 28-dic-2026).
