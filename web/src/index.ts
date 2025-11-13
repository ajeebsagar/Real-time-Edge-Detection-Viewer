const imgEl = document.getElementById("frame") as HTMLImageElement
const statsEl = document.getElementById("stats") as HTMLDivElement

let frame = 0
let last = performance.now()
let fps = 0

function updateStats(width: number, height: number) {
	const now = performance.now()
	frame++
	if (now - last >= 1000) {
		fps = frame
		frame = 0
		last = now
	}
	statsEl.textContent = `FPS: ${fps} | ${width}x${height}`
}

function loadSample() {
	// This could be replaced with a base64 string exported from Android
	// For the demo, we load a static processed sample from /dist/sample.png
	imgEl.onload = () => {
		updateStats(imgEl.naturalWidth, imgEl.naturalHeight)
	}
	imgEl.src = "sample_640×426.png"
}

loadSample()


