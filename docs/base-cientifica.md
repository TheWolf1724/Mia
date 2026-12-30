# MIA: base científica del motor y de los textos (auditoría, 30 dic 2026)

> Estado tras la auditoría: aplicados los puntos 1.1 a 1.8 (el 1.4, mostrando solo lo registrado en Análisis e
> informe) y, de la sección 4, la predicción desde la ovulación medida y el margen que se ajusta. El resto de la
> sección 4 y lo marcado como no implementado sigue pendiente. Las líneas citadas son las de la versión 0.5.0.

Solo lectura del código. Marcas: **R** respaldado, **D** discrepa, **SF** sin fuente, **NV** no verificado (no pude abrir la fuente).
"(sec.)" = comprobado en una fuente secundaria revisada por pares, no en la primaria.

Rutas: `E/` = engine/src/main/kotlin/io/github/thewolf1724/mia/engine/ ; `A/` = app/src/main/kotlin/io/github/thewolf1724/mia/

## 0. Fuentes abiertas y cifra exacta

| Id | Fuente | Qué dice (comprobado) |
|---|---|---|
| BULL | Bull 2019, doi:10.1038/s41746-019-0152-7 (texto completo vía NCBI, PMC6710244) | 612 613 ciclos ovulatorios, 124 648 usuarias: ciclo 29,3 ± 5,2; regla 4,0 ± 1,5; folicular 16,9 ± 5,3; lútea 12,4 ± 2,4; variación intrapersonal (DE por usuaria) 2,6 ± 2,5. 40-45 años: ciclo 27,4; 18-24: 30,3. 13 % de ciclos de 28 d. Lútea definida como "del día siguiente a la ovulación al día anterior a la regla". Incluye ciclos de 10-90 d. Financiado por Natural Cycles. |
| LI20 | Li 2020, doi:10.1038/s41746-020-0269-8 (PMC7250828) | Clue, 378 694 usuarias de 21-33 años: ciclo 29,73 (mediana 29); regla 4,08 (mediana 4); mediana de la diferencia entre ciclos consecutivos 3 d; >9 d separa a las muy variables (7,68 %). |
| LI21 | Li 2021, arxiv.org/abs/2102.12439 (resumen) | Modelo jerárquico que tiene en cuenta explícitamente los olvidos de registro; >186 000 usuarias, >2 M ciclos. |
| URT | Urteaga 2021, PMLR 149 (resumen, PMID 35072087) | Modelo generativo con predicciones de ciclo calibradas. |
| APPLE | H. Li 2023, doi:10.1038/s41746-023-00848-1 (resumen) | 165 668 ciclos: la variabilidad es mínima a los 35-39; +46 % en <20, +45 % en 45-49, +200 % en >50. A partir de los 50 el ciclo se alarga. |
| W95 | Wilcox 1995, doi:10.1056/NEJM199512073332301 (resumen) | Concepción solo en 6 días que terminan el día de la ovulación; probabilidad 0,10 (-5) a 0,33 (día 0). |
| W00 | Wilcox 2000, doi:10.1136/bmj.321.7271.1259 (resumen) | Solo ~30 % tiene la ventana entera entre los días 10 y 17; entre los días 6 y 21 siempre ≥10 % de probabilidad de estar en ventana. |
| FEH | Fehring 2006, doi:10.1111/j.1552-6909.2006.00051.x (resumen) | 1 060 ciclos: 28,9 ± 3,4; 42,5 % de mujeres con variación >7 d; solo 25 % con toda la fase fértil entre los días 10-17. |
| FIGO | Munro 2018, doi:10.1002/ijgo.12666 (PDF de pure.ed.ac.uk) | Frecuencia normal 24-38 d; duración ≤8 d; variación máxima: 18-25 años ≤9, 26-41 ≤7, 42-45 ≤9. Revisión FIGO 2023 (PMC10952771): las métricas se basan en los **6 meses** previos. |
| ACOG651 | doi:10.1097/AOG.0000000000001215 | Primaria: solo resumen (la web devolvió 402). (sec., PMC8842072, PMC9406411, PMC8972894): 90 % de ciclos adolescentes 21-45 d; >90 d es percentil 95; media ~32 d el primer año. |
| PCOS23 | Teede 2023, doi:10.1210/clinem/dgad463 (PMC10505534) | Irregular: 1 a <3 años pos-menarquia <21 o >45; ≥3 años <21 o >35 o <8 ciclos/año; >1 año, un ciclo >90 d. |
| STRAW | Harlow 2012, STRAW+10 (PMC3340903) | Transición temprana: diferencia persistente ≥7 d entre ciclos consecutivos; tardía: amenorrea ≥60 d. |
| WHO80 | PMID 6775535 (resumen) | Inicio de subida de LH (sangre) a ovulación: mediana 32 h (IC95 23,6-38,2); pico: 16,5 h. |
| ECO | Ecochard 2001, doi:10.1111/j.1471-0528.2001.00194.x | Pico LH urinario a evidencia ecográfica +0,46 d; ~10 % adelantadas y ~23 % tardías respecto a lo esperado por LH. |
| DIR | Direito 2013, doi:10.1016/j.fertnstert.2012.08.047 | Los patrones de subida de LH son muy variables (283 ciclos). |
| LEN | Lenton 1984, doi:10.1111/j.1471-0528.1984.tb04831.x | Lútea normal (desde pico LH) 14,13 ± 1,41; ≤9 d siempre anormal. |
| CRA | Crawford 2017, doi:10.1016/j.fertnstert.2016.11.022 | Lútea corta (≤11 d incluyendo el día de ovulación) en 18 % de ciclos; a 12 meses sin más infertilidad. |
| HEN | Henry 2024, doi:10.1093/humrep/deae215 | 53 mujeres, 1 año: varianza intrapersonal mediana ciclo 3,1, folicular 5,2, lútea 3,0 d²; 55 % tuvo >1 fase lútea <10 d. |
| JG | Jackson y Glasier 2011, doi:10.1097/AOG.0b013e31820ce18c | Posparto sin lactancia: primera ovulación media día 45-94; la mayoría no ovula antes de 6 semanas. |
| NHS-P | nhs.uk/conditions/periods/ | Ciclo habitual 21-35 d; regla 2-7 d, "usually about five days". |
| NHS-M | nhs.uk/conditions/stopped-or-missed-periods/ | Consultar tras 3 reglas perdidas; causas: embarazo, estrés, perimenopausia, SOP, pérdida de peso, sobrepeso, ejercicio, anticonceptivos hormonales, lactancia (y tiroides, etc.). |
| CDC | cdc.gov/female-blood-disorders/about/heavy-menstrual-bleeding.html | Regla >7 d se considera abundante; coágulos grandes, cambiar protección en <2 h. |
| LNG | Raymond 2006, doi:10.1016/j.contraception.2005.10.006 | Anticoncepción de urgencia con levonorgestrel: en las 3 primeras semanas acorta ese ciclo; el efecto depende del momento. |
| XIAO | Xiao 1995, doi:10.1016/0010-7824(95)00102-g | DIU de levonorgestrel a los 6 años: ovulación en 11 de 14 mujeres. |
| NIST | itl.nist.gov/div898/handbook/eda/section3/eda35h.htm | z modificado 0,6745·(x-mediana)/MAD; \|z\|>3,5 posible atípico (Iglewicz-Hoaglin). |
| T36 | PMC6265623 y PMC5689497 (sec.) | Regla "3 sobre 6". La primera usa 0,2 °C (con temperatura de muñeca); la segunda la enuncia en °F. El umbral de 0,2 °C **no** lo pude confirmar en una primaria. |
| ACOG700 | doi:10.1097/AOG.0000000000002046 (resumen, sin la cifra) | 280 d desde la última regla confirmado solo (sec.) en PMC13711609 (Naegele). |
| ACI | Gibbs y Candès 2021, arxiv.org/abs/2106.00170 | Inferencia conforme adaptativa: cobertura a largo plazo aun con cambios de distribución. |

## 1. Errores importantes (por prioridad)

1. **Ovulación prevista un día tarde (D).** `E/CyclePredictor.kt:70,167,182` hace `ovulación = próxima regla - lutealDays` con 12,4 -> 12. BULL define la lútea sin contar el día de ovulación (29,3 = 16,9 + 12,4), así que `próxima regla - ovulación = 13,4`. Propuesta: prior 13,4 en la convención del código (lútea Bull + 1), o restar `lutealDays + 1`. Lo aprendido con LH/temperatura (`:66`) ya usa la convención "diferencia de fechas" y es coherente; solo fallan el prior y el valor que introduce la usuaria, cuya definición debe fijarse en `A/ui/Settings.kt:116` ("Días entre la ovulación y la regla siguiente" es ambiguo).
2. **LH positivo de hoy ignorado (bug confirmado por lectura).** `E/Model.kt:141,145`: `lhDay = LH+1` y se exige `lhDay < today+1`. Con LH = hoy no se cumple. Corrección: filtrar el test (`<= today`), no la ovulación estimada; permitir `ov = mañana`.
3. **Retraso falso con ovulación tardía.** La próxima regla sale solo del modelo de longitud (`CyclePredictor.kt:113-130`); la ovulación confirmada solo cambia la ventana actual (`:181`). `A/core/Forecasting.kt:50-54` fija además `expected` al final de la regla. Corrección: con LH/TB en el ciclo en curso, `próxima = ov + lútea personal`, intervalo de la predictiva lútea, y que `Outlook.expected` lo use.
4. **"Ciclo medio", "Regla media", "Variabilidad" no son lo que dicen.** `CyclePredictor.kt:77-79` devuelve medias posteriores encogidas hacia 29 y 5; se muestran como medias propias en `A/ui/Analysis.kt:128-130,187,314-316` (incluido el **informe para el médico**) y `A/ui/Today.kt:399-400`. Propuesta: mostrar media/mediana y rango observados de ciclos válidos ("con N ciclos"), y aparte "estimación del modelo". En el informe médico, solo datos observados.
5. **Anticoncepción hormonal (D).** `CyclePredictor.kt:100`: "los sangrados por deprivación no son ciclos ovulatorios". No vale para todos los métodos (XIAO: con DIU-LNG muchas ovulan). Propuesta: "Con anticoncepción hormonal MIA no calcula ovulación ni ventana fértil: el método puede alterar el sangrado y la ovulación".
6. **Ventana fértil de Análisis distinta de la del motor (D).** `A/ui/Stats.kt:32` usa ov-5..ov+1 (7 días); W95: ov-5..ov. `A/ui/Analysis.kt:59,82` usa lútea 13; el motor 12,4.
7. **Regularidad FIGO mal aplicada (D).** `CyclePredictor.kt:278-282`: usa 12 meses (FIGO 2023: 6 meses) y aplica ≤9 a <18 y >45 (FIGO solo define 18-45). Propuesta: ventana de 6 meses; sin aviso fuera de 18-45.
8. **Prior de la regla (D).** `CyclePredictor.kt:56` usa 5 d; BULL 4,0 y LI20 4,08 (NHS dice "about five"). Propuesta: 4,0.

## 2. Inventario del motor

| archivo:línea | Constante / regla | Marca | Fuente / propuesta |
|---|---|---|---|
| CyclePredictor.kt:18 | HORIZON 13 ciclos | SF | Decisión de producto. No hay evidencia de utilidad a un año. |
| :30 | edad admitida 8..70; edad = año-año | SF | Producto; error ±1 año. |
| :33 | "teen" <16 | SF | ACOG/PCOS23 se expresan en años desde la menarquia; no se pregunta. |
| :37 | typicalCycle 18..90 | SF | Producto (BULL incluye 10-90). |
| :38 | mu0 29 | R | BULL 29,3 (21-33 años LI20 29,73). |
| :38 | mu0 28 si ≥40 | D leve | BULL 40-45: 27,4; APPLE: >50 se alarga. |
| :38 | mu0 30 si <16 | SF/D | ACOG (sec.) ~32 el primer año; BULL 18-24 30,3 (no son <16). Propuesta 32 declarando que es primer año ginecológico. |
| :39; Model.kt:32 | kappa0 0,6 / 1,0; alpha0 3; beta0 12,5 | SF (calibración) | E[σ²]=6,25 (DE 2,5) compatible con BULL 2,6 y HEN. La DE marginal a priori del ciclo es ~4,1 frente a 5,2 poblacional (BULL): intervalo inicial estrecho. Probar kappa0≈0,3. |
| :40 | alpha0 2 en peri/teen (más cola) | dirección R, valor SF | APPLE (+45-46 % de variabilidad). Además, con beta fija, alpha=2 duplica E[σ²]. Falta graduar 45-49 y >50 aunque no esté en modo peri. |
| :42 | vida media 12 (6 peri/posparto) | SF | Ajustar por retrovalidación (sección 4). |
| :54 | duraciones válidas 2..15 | SF | Excluir 1 día y >15 sesga; documentar. |
| :56 | prior regla 5, kappa 1, alpha 3, beta 4 | media D; DE R | media 4,0; DE ~1,41 concuerda con BULL 1,5. |
| :60 | duración 1..12 | SF | |
| :67 | lútea válida 7..20 | SF / sesgo | Excluye lúteas cortas reales (HEN) y sesga la media al alza. Probar 5..20. |
| :70 | 12,4; 8..18; kappa 1, alpha 3, beta 8 | 12,4 D (convención); resto SF | DE a priori 2 d, compatible con BULL 2,4 / HEN ~1,7. |
| :74-75 | ≥2 de las últimas 3 lúteas <10 d | umbral parcialmente R | HEN define corta <10; LEN ≤9; CRA ≤11 con otra convención. La cifra del código incluye el día extra: con lútea tipo BULL sería `F-1 < 10`. El "2 de 3" SF. |
| :90-91 | semana = d/7; parto = última regla + 280; 0..300 | R (sec.) / 300 SF | ACOG700, PMC13711609. |
| :96 | posparto: "La ovulación puede ocurrir antes de la primera regla" | R | JG. "durante unos meses" SF. |
| :100 | texto anticoncepción | D | ver 1.5. |
| :115 | floor 15 d | SF | |
| :117 | truncar si d > q0,10 | SF (diseño) | La condición L>d es correcta en cualquier momento. |
| :125 | texto retraso: estrés, viajes, enfermedad, embarazo | R parcial | NHS-M: embarazo, estrés, peso, ejercicio... "viajes" y "enfermedad" genérica SF. |
| :161 | "stale" >90 d | R parcial | 90 d como límite (PCOS23/ACOG); su uso para pausar es producto. |
| :168,185 | ventana ov-5..ov | R | W95. Como ventana puntual con intervalo de ciclo ancho es optimista (W00, FEH). |
| :251 | <10 d se fusionan | SF | |
| :245,252 | sangrado máx. 20 d | SF | |
| :275 | rango 24-38 (≥18 o sin edad); 21-45 (<18) | R / R (sec.) | FIGO; ACOG. 21-45 para <18 es simplificación (PCOS23: 21-35 a ≥3 años de la menarquia). |
| :276 | ≥3 de los últimos 6 fuera de rango | SF | Heurística propia. FIGO pide patrón de 6 meses. |
| :280 | ≤7 (26-41), ≤9 resto | R en 18-45; D fuera | ver 1.7. ≥4 ciclos: SF. |
| :285 | >90 d sin regla: consultar | R | PCOS23, ACOG (sec.), NHS-M (3 reglas). |
| :286 | peri ≥60 d | R | STRAW. STRAW temprana (≥7 d entre consecutivos) no está implementada. |
| :288 | regla >8 d | R | FIGO ≤8. CDC usa >7 como "abundante": mencionar además coágulos y cambio de protección <2 h. |
| Model.kt:11-14 | pesos VALID 1, ATYPICAL 0,3, MISSED 0 | SF | |
| Model.kt:30 | pi_k 0,90/0,08/0,02 | SF | LI21 aprende la probabilidad de olvido de datos; no avala estas cifras. |
| :62 | vida media/2 durante 6 ciclos | SF | |
| :67 | >120 d excluido | SF | |
| :71 | p≥0,8, con ≥3 ciclos | SF | |
| :72-73 | >max(50, 1,6·mu), k 2..3 | SF | |
| :77-84 | 3 "olvidos" ≤90 d, ±20 % = patrón largo | SF | |
| :90 | atípico <15 o >90 | SF | BULL incluye 10-90 y usa la categoría 15-20. |
| :91-96 | ≥4 ciclos, últimos 12, MAD≥1, z>3,5 | R el 3,5 y 1,4826=1/0,6745 (NIST); resto SF | |
| :98-103 | ≥3 atípicos en 6 = cambio | SF | |
| :121-129 | 3 sobre 6 con +0,2 °C | R (sec.), 0,2 °C NV en primaria | T36. El diseño (§7.2) promete excluir fiebre/alcohol/mal sueño y **no está implementado**. |
| :137 | ov = último día bajo (subida-1) | R | BULL usa la misma definición de EDO. |
| :141 | ov = primer LH+ + 1 | R | WHO80 32 h; ECO. Con dispersión: ±1 d. Varios positivos (SOP): la regla neg-pos-neg del diseño no está implementada. |
| :143 | coincidencia LH-TB ±1 d | SF | |

## 3. Inventario de app/ y docs/

| archivo:línea | Elemento | Marca | Nota |
|---|---|---|---|
| A/ui/Onboarding.kt:199 | "Lo habitual es entre 21 y 35 días" | R (NHS-P), incoherente | El motor avisa con 24-38 (FIGO). Unificar y citar. |
| Onboarding.kt:196,200 ; Settings.kt:112-116 ; Reminders.kt:50 | arranques 5 / 28 / 13; rangos 15..90, 1..14, 8..18 | 5 R parcial (NHS), 28 D (BULL 29,3), 13 D/ambiguo | Arranques 29 (o 28 como NHS), 4-5, 13. |
| A/ui/CycleRing.kt:40,121-128 | 28 por defecto; demo 28 con ovulación día 14 | D menor | BULL: no usar 28/14 como norma. Demo ilustrativa. |
| A/ui/Stats.kt:28,43-44 | ciclo >90 sin fase; media 15..90, defecto 28 | SF / D menor | |
| Stats.kt:32 | ventana 7 días | D | W95. |
| A/ui/Analysis.kt:59,82 | lútea 13 | D (incoherente) | Usar la lútea aprendida del motor. |
| Analysis.kt:121 ; Settings.kt:92,206-208 | no es producto sanitario ni anticonceptivo; no hay días seguros | R (W00 para "no hay días seguros") | El estatus regulatorio no se auditó (NV). |
| A/ui/Common.kt:69 ; CyclePredictor.kt:21 ; Notifications.kt:42-47 | avisos de estimación | R | W00. |
| A/ui/Today.kt:97 | semana de embarazo hasta 42 | SF | |
| Today.kt:102 | >60 d de retraso: "Hace tiempo" | SF (producto) | |
| Today.kt:221 | un profesional puede confirmar el test | sin cifra | |
| Today.kt:282 | causas de retraso | R parcial | NHS-M; "viajes, cambios de rutina" SF. |
| Today.kt:214 | test positivo mirado 14 d | producto | |
| A/ui/Log.kt:387-389 | valores iniciales 36,5 °C / 60 kg / 8 h | SF | Riesgo: guardar un valor inventado como dato. No prerrellenar (usar el último registro). |
| A/data/Pure.kt:331,334 | hueco 1 d; 10 d entre reglas | hueco R (LI20 usa la misma regla); 10 d SF | |
| A/data/Catalog.kt:36 | manchado no es regla | R | BULL, LI20. |
| A/reminders/ReminderLogic.kt:12 ; core/Model.kt:36,38 | 14 d de insistencia; 2 d antes; 10/16/21 h | producto | |
| Catalog med_emergency / med_hormonal | se registran y el motor los ignora | hueco | LNG: el ciclo puede acortarse o alargarse. |
| docs/arquitectura/algoritmo-prediccion.md §3 | 29,3; 16,9; 12,4; 13 %; 24-38; ≤7/≤9; ≤8; 21-45; Wilcox; STRAW; PCOS; posparto; WHO | R | "-3,2 d" folicular R (BULL). "lútea IC95 7-17" NV. |
| §3 | retorno de fertilidad tras anticonceptivos [18][19]; Su 2017 [13]; CRPS [21]; Murphy [17]; MDR/FDA [20] | NV | No abiertas. |
| §4.2, §5, §9 | hiperparámetros y umbrales | SF | Son elecciones propias; decirlo así. |
| §6 | POSPARTO ensancha kappa; TRAS_ANTICONCEPCION; SOP; LACTANCIA; adolescencia por menarquia | no implementado | Actualizar el documento o el código. |
| §7.1 | ventana difusa con IC80 | no implementado | |
| §7.2-7.3 | exclusión de días alterados; SOP neg-pos-neg | no implementado | |
| SyntheticEvaluationTest.kt:82-83 | cobertura 0,70-0,90 / 0,85-0,98 | más laxo que el diseño (0,75-0,85 / 0,92-0,97) | |

## 4. Aprendizaje personal en el móvil (propuestas)

Todo es cálculo puro sobre el historial; nada sale del dispositivo.

1. **Predicción en dos fases cuando hay LH/TB** (BULL: la variación del ciclo viene sobre todo de la folicular; HEN: lútea menos variable). Antes de ovular: modelo de ciclo. Tras LH+/TB: `ov + lútea personal`. Prueba: simulador con folicular variable y lútea estable; medir MAE e intervalo antes/después; caso de ovulación el día 30 sin falso retraso.
2. **Fase lútea personal** (ya existe la base): prior 13,4; admitir 5..20; guardar fuente (LH, TB, ambas) y dar menos peso a la menos fiable (ECO: LH discrepa en parte de los ciclos). Mostrar "tu fase lútea: X (N ciclos)". Prueba: recuperar una lútea conocida de 10 y de 15 con 3, 6, 12 ciclos.
3. **Variabilidad individual**: mostrar y usar la mediana de la diferencia entre ciclos consecutivos (LI20), robusta a un atípico; priors de dispersión por edad (APPLE, BULL tabla 2). Prueba: perfiles sintéticos por edad generados con las tablas publicadas, no con el propio modelo.
4. **Olvidos aprendidos**: en vez de pi_k fijo, Beta-Binomial con las respuestas de la usuaria ("sí, faltaba" / "fue así") (idea de LI21, no es su modelo exacto). Prueba: olvidos al 0 %, 5 %, 25 %; precisión ≥0,9.
5. **Calibración con predicciones pasadas**: rehacer en orden cronológico `predict()` para cada ciclo ya cerrado (el motor es puro; no hace falta guardar nada) y calcular cobertura y error. Ajustar un factor de anchura por inferencia conforme adaptativa (ACI: alpha(t+1) = alpha(t) + gamma·(alpha - fallo)), encogido hacia 1 con pocos ciclos (ese encogimiento es propio, sin fuente; ACI garantiza cobertura solo a largo plazo). Mostrar "en tus últimos N ciclos acerté ±2 días K veces". Prueba: series con varianza que se dobla a mitad; cobertura rodante 75-85 %.
6. **Selección de vida media** (6, 12, 24, sin pesos) por puntuación predictiva en la retrovalidación propia, solo con ≥8 ciclos. CRPS/log score (Gneiting: NV). Prueba: series estacionarias frente a series con salto.
7. **Atípicos**: mantener z de NIST; aprovechar el contexto ya registrado (enfermedad, pastilla del día después, anticonceptivo, test de embarazo) para bajar el peso de ese ciclo y ensanchar el siguiente (LNG). Pedir confirmación antes. Prueba: inyectar ciclos alterados etiquetados.
8. **Ventana fértil probabilística**: combinar la distribución del día de ovulación (longitud menos lútea) con la probabilidad por día de W95; la ventana se ensancha si hay incertidumbre (W00, FEH) y se estrecha con LH. Nunca presentar "días no fértiles". Prueba: fracción de ovulaciones reales simuladas dentro de la ventana, por nº de ciclos.
9. **Temperatura**: casilla "dato alterado" (fiebre, alcohol, mal sueño) y excluirlo (BULL excluye temperaturas "desviadas").

**Cómo probar sin datos reales**: generador con semilla y verdad conocida (folicular y lútea separadas con las medias y DE de BULL por edad; LH positivo con retraso de 0-2 días; TB con ruido y días ausentes; olvidos; ovulación tardía; píldora de urgencia). Métricas por tramo de nº de ciclos: MAE, cobertura 80/95, anchura, aciertos ±2, precisión de olvidos, error de ovulación; líneas base: mediana de 6 y media de 3. Limitación: el simulador no demuestra validez clínica.

**Base de conocimiento citada**: un único fichero (p. ej. `engine/.../Evidence.kt`) con cada constante, su DOI/URL y la marca "evidencia" o "elección de diseño", una pantalla "Fuentes" en la app y un test que impida añadir constantes sin entrada.

## 5. Límites de esta auditoría
- Varias fuentes solo por resumen (W95, W00, FEH, APPLE, LI21, URT, WHO80, etc.). NICE CKS no se abrió.
- Cifras (sec.) no contrastadas con la primaria.
- No se ejecutó ningún test ni build; los bugs salen de leer el código.
