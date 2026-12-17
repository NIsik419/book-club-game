#!/usr/bin/env node
import fs from 'node:fs/promises'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import sharp from 'sharp'

const VALID_HEROINES = new Set([
  'seoha',
  'chaerin',
  'ara',
  'jiwoo',
  'soeun',
  'history',
  'otaku',
  'business',
])

const SCRIPT_DIR = path.dirname(fileURLToPath(import.meta.url))
const FRONTEND_DIR = path.resolve(SCRIPT_DIR, '..')
const ASSETS_DIR = path.join(FRONTEND_DIR, 'public', 'assets')

function usage() {
  console.log(`Usage: npm run art -- <input-folder> [--force]

Input PNG filenames:
  <heroineId>_<name>.png  -> public/assets/heroines/<heroineId>/<name>.webp
  bg_<name>.png           -> public/assets/backgrounds/<name>.webp

Valid heroineIds: ${[...VALID_HEROINES].join(', ')}
Options:
  --force, -f   Overwrite existing .webp files`)
}

function parseTarget(filename) {
  const stem = filename.replace(/\.png$/i, '')
  const sep = stem.indexOf('_')
  if (sep <= 0 || sep === stem.length - 1) {
    return { error: `invalid filename (expected <heroineId>_<name>.png or bg_<name>.png)` }
  }
  const prefix = stem.slice(0, sep).toLowerCase()
  const name = stem.slice(sep + 1)
  if (!/^[a-z0-9_-]+$/i.test(name)) {
    return { error: `invalid asset name "${name}" (only letters, digits, _, - allowed)` }
  }
  if (prefix === 'bg') {
    return {
      targetPath: path.join(ASSETS_DIR, 'backgrounds', `${name}.webp`),
      relTarget: `public/assets/backgrounds/${name}.webp`,
    }
  }
  if (!VALID_HEROINES.has(prefix)) {
    return {
      error: `unknown heroineId "${prefix}" (valid: ${[...VALID_HEROINES].join(', ')})`,
    }
  }
  return {
    targetPath: path.join(ASSETS_DIR, 'heroines', prefix, `${name}.webp`),
    relTarget: `public/assets/heroines/${prefix}/${name}.webp`,
  }
}

async function exists(filePath) {
  try {
    await fs.access(filePath)
    return true
  } catch {
    return false
  }
}

function fmtKB(bytes) {
  return `${(bytes / 1024).toFixed(1)} KB`
}

function printTable(rows) {
  const headers = ['Source', 'Target', 'Status', 'Before', 'After', 'Saved']
  const data = rows.map((r) => [r.source, r.target, r.status, r.before, r.after, r.saved])
  const widths = headers.map((h, i) => Math.max(h.length, ...data.map((row) => row[i].length)))
  const line = (cols) => cols.map((c, i) => c.padEnd(widths[i])).join('  ')
  console.log('')
  console.log(line(headers))
  console.log(widths.map((w) => '-'.repeat(w)).join('  '))
  for (const row of data) console.log(line(row))
  console.log('')
}

async function main() {
  const args = process.argv.slice(2)
  const force = args.includes('--force') || args.includes('-f')
  const positional = args.filter((a) => a !== '--force' && a !== '-f')

  if (positional.length === 0 || args.includes('--help') || args.includes('-h')) {
    usage()
    process.exit(positional.length === 0 ? 1 : 0)
  }

  const inputDir = path.resolve(positional[0])
  let entries
  try {
    entries = await fs.readdir(inputDir, { withFileTypes: true })
  } catch (err) {
    console.error(`Error: cannot read input folder "${inputDir}": ${err.message}`)
    process.exit(1)
  }

  const pngs = entries
    .filter((e) => e.isFile() && /\.png$/i.test(e.name))
    .map((e) => e.name)
    .sort((a, b) => a.localeCompare(b))

  if (pngs.length === 0) {
    console.log(`No .png files found in ${inputDir}`)
    return
  }

  const rows = []
  const errors = []
  let skippedExisting = 0
  let overwrittenCount = 0

  for (const file of pngs) {
    const parsed = parseTarget(file)
    if (parsed.error) {
      errors.push(`${file}: ${parsed.error}`)
      rows.push({
        source: file,
        target: '-',
        status: 'REFUSED',
        before: '-',
        after: '-',
        saved: '-',
      })
      continue
    }

    const srcPath = path.join(inputDir, file)
    const { targetPath, relTarget } = parsed
    const alreadyExists = await exists(targetPath)

    if (alreadyExists && !force) {
      skippedExisting++
      rows.push({
        source: file,
        target: relTarget,
        status: 'SKIPPED (exists)',
        before: '-',
        after: '-',
        saved: '-',
      })
      continue
    }

    const beforeBytes = (await fs.stat(srcPath)).size
    await fs.mkdir(path.dirname(targetPath), { recursive: true })
    await sharp(srcPath)
      .webp({ quality: 85, alphaQuality: 100, effort: 5 })
      .toFile(targetPath)
    const afterBytes = (await fs.stat(targetPath)).size
    const savedPct = beforeBytes > 0 ? `${(((beforeBytes - afterBytes) / beforeBytes) * 100).toFixed(1)}%` : '0.0%'

    if (alreadyExists) overwrittenCount++
    rows.push({
      source: file,
      target: relTarget,
      status: alreadyExists ? 'OVERWRITTEN' : 'WRITTEN',
      before: fmtKB(beforeBytes),
      after: fmtKB(afterBytes),
      saved: savedPct,
    })
  }

  printTable(rows)

  if (skippedExisting > 0) {
    console.warn(
      `Warning: ${skippedExisting} file(s) already existed and were skipped. Pass --force to overwrite.\n` +
      `Note: browsers cache art assets for 1 day (max-age=86400), so replaced images may take up to 1 day to refresh on phones.`,
    )
  }
  if (overwrittenCount > 0) {
    console.warn(
      `Warning: ${overwrittenCount} existing file(s) overwritten. Browsers cache art assets for 1 day (max-age=86400), so phones may keep the old image for up to 1 day.`,
    )
  }
  if (errors.length > 0) {
    console.error('\nRefused files:')
    for (const msg of errors) console.error(`  - ${msg}`)
    process.exit(1)
  }
}

main().catch((err) => {
  console.error(err)
  process.exit(1)
})
