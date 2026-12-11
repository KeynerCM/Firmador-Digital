/**
 * Interfaz gráfica JavaFX con patrón MVVM.
 *
 * <p>Las vistas ({@code view}) solo se enlazan a los ViewModels ({@code viewmodel}), que usan los
 * casos de uso y los servicios de {@link io.github.keynercm.firmador.ui.UiServices}. La interfaz no
 * conoce DSS, PDFBox ni la tarjeta: la raíz de composición le entrega esas piezas.
 */
package io.github.keynercm.firmador.ui;
