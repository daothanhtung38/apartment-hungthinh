const fs = require('node:fs'),
  path = require('node:path')
const source = JSON.parse(
  fs.readFileSync(path.join(__dirname, '../../design/figma/exports/scenes.json'), 'utf8'),
)
const dir = path.join(__dirname, '../public/icons')
fs.mkdirSync(dir, { recursive: true })
const tones = {
  muted: source.colors.muted,
  primary: source.colors.primary,
  white: source.colors.white,
  mint: '#9ABCB0',
  amber: source.colors.amber,
  red: source.colors.red,
  blue: source.colors.blue,
}
for (const [name, body] of Object.entries(source.icons))
  for (const [tone, color] of Object.entries(tones))
    for (const size of [16, 18, 20, 24, 32])
      fs.writeFileSync(
        path.join(dir, `${name}-${tone}-${size}.svg`),
        `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="${color}" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">${body}</svg>`,
      )
console.log('Exported existing Figma source icons with their intended colors and dimensions.')
