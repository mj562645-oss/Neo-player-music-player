import { KOTLIN_ARCHITECTURE } from '../data/seedLibrary';

const BACKEND_TECH = [
  { layer: 'Core implementation', target: 'Kotlin (Android)', webEquivalent: 'TypeScript + Express' },
  { layer: 'Architecture', target: 'Modular Clean Architecture', webEquivalent: 'Decoupled intelligence modules' },
  { layer: 'Database', target: 'Room / SQLite', webEquivalent: 'Local-first browser storage' },
  { layer: 'Metadata enrichment', target: 'MusicBrainz', webEquivalent: 'Live MusicBrainz WS/2 API' },
  { layer: 'Artwork discovery', target: 'Cover Art Archive', webEquivalent: 'Live Cover Art Archive lookup' },
  { layer: 'Audio analysis', target: 'TarsosDSP', webEquivalent: 'Web Audio API feature extractor' },
  { layer: 'Intent & tagging AI', target: 'ONNX Runtime / Hybrid', webEquivalent: 'Server-side Gemini Interactions API' },
  { layer: 'Background scheduler', target: 'WorkManager', webEquivalent: 'Weekly playlist auto-refresh' },
];

const PRINCIPLES = [
  { title: 'Local-first', detail: 'Core indexing, offline filename parsing, audio analysis, and taste storage run without internet.' },
  { title: 'Hybrid enrichment', detail: 'Online MusicBrainz, cover art, and Gemini reasoning enrich uncertain tags when available.' },
  { title: 'Non-destructive', detail: 'Every tag correction is previewed with Verified vs. Inferred labels and stored with one-click Undo.' },
  { title: 'Explainable', detail: 'Shows why tags changed, how confidence was weighted, and why each song fits its playlist slot.' },
];

export function ArchitectureView() {
  return (
    <div className="space-y-8">
      <div className="space-y-2 max-w-2xl">
        <h1 className="text-3xl font-semibold tracking-tight text-white">Neo Intelligence Architecture</h1>
        <p className="text-sm text-zinc-400 leading-relaxed">
          Reference blueprint linking the <span className="font-mono text-zinc-200">com.neoplayer.music</span> Android Clean Architecture package structure directly to the live intelligence modules running in this workspace.
        </p>
      </div>

      {/* Principles */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-6 py-5 border-y border-white/[0.08]">
        {PRINCIPLES.map((item) => (
          <div key={item.title} className="space-y-1.5">
            <h2 className="text-sm font-medium text-white">{item.title}</h2>
            <p className="text-xs text-zinc-400 leading-relaxed">{item.detail}</p>
          </div>
        ))}
      </div>

      {/* Kotlin Package Mapping */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {KOTLIN_ARCHITECTURE.map((pkg) => (
          <section key={pkg.packageName} className="border border-white/[0.08] rounded-lg bg-[#111318] p-5 space-y-4">
            <div className="space-y-1">
              <h3 className="text-sm font-medium text-[#F5D29A] font-mono">{pkg.packageName}</h3>
              <p className="text-xs text-zinc-400 leading-relaxed">{pkg.role}</p>
            </div>
            <div className="divide-y divide-white/[0.06] text-xs">
              {pkg.files.map((file) => (
                <div key={file.name} className="py-2 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-1">
                  <span className="font-mono text-zinc-200">{file.name}</span>
                  <span className="text-zinc-500">{file.mapsTo}</span>
                </div>
              ))}
            </div>
          </section>
        ))}
      </div>

      {/* Technology Table */}
      <div className="border border-white/[0.08] rounded-lg bg-[#111318] overflow-x-auto">
        <table className="w-full text-left border-collapse text-sm min-w-[600px]">
          <thead>
            <tr className="border-b border-white/[0.08] text-xs font-medium text-zinc-400">
              <th className="py-3 px-4">Layer</th>
              <th className="py-3 px-4">Android Backend Target</th>
              <th className="py-3 px-4">Live Workspace Equivalent</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-white/[0.06] text-xs">
            {BACKEND_TECH.map((row) => (
              <tr key={row.layer}>
                <td className="py-3 px-4 font-medium text-zinc-200">{row.layer}</td>
                <td className="py-3 px-4 text-zinc-400">{row.target}</td>
                <td className="py-3 px-4 font-mono text-zinc-300">{row.webEquivalent}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
