package lab1.svag.calculator

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private val viewModel: CalculatorViewModel by viewModels()


    private lateinit var tvDisplay: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvDisplay = findViewById(R.id.tvDisplay)

        val numberButtons = mapOf(
            R.id.btn0 to "0",
            R.id.btn1 to "1",
            R.id.btn2 to "2",
            R.id.btn3 to "3",
            R.id.btn4 to "4",
            R.id.btn5 to "5",
            R.id.btn6 to "6",
            R.id.btn7 to "7",
            R.id.btn8 to "8",
            R.id.btn9 to "9"
        )

        for ((id, value) in numberButtons) {
            findViewById<Button>(id).setOnClickListener {
                viewModel.onNumber(value)
                updateDisplay()
            }
        }

        findViewById<Button>(R.id.btnPlus).setOnClickListener {
            viewModel.onOperator("+"); updateDisplay() }
        findViewById<Button>(R.id.btnMinus).setOnClickListener {
            viewModel.onOperator("-"); updateDisplay() }
        findViewById<Button>(R.id.btnMul).setOnClickListener {
            viewModel.onOperator("×"); updateDisplay() }
        findViewById<Button>(R.id.btnDiv).setOnClickListener {
            viewModel.onOperator("÷"); updateDisplay() }
        findViewById<Button>(R.id.btnPercent).setOnClickListener {
            viewModel.onPercent(); updateDisplay() }

        findViewById<Button>(R.id.btnEquals).setOnClickListener {
            viewModel.onEquals(); updateDisplay() }
        findViewById<Button>(R.id.btnClear).setOnClickListener {
            viewModel.onClear(); updateDisplay() }
        findViewById<Button>(R.id.btnBack).setOnClickListener {
            viewModel.onBack(); updateDisplay() }
        findViewById<Button>(R.id.btnDot).setOnClickListener {
            viewModel.onDot(); updateDisplay() }
        findViewById<Button>(R.id.btn00).setOnClickListener {
            viewModel.onDoubleZero(); updateDisplay() }

        updateDisplay()
    }

    private fun updateDisplay() {
        tvDisplay.text = viewModel.displayValue
    }
}