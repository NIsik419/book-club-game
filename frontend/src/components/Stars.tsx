export default function Stars({ value, onChange }: { value: number; onChange?: (v: number) => void }) {
  return (
    <div className={`stars ${onChange ? 'editable' : ''}`}>
      {[1, 2, 3, 4, 5].map((n) => (
        <button key={n} type="button" disabled={!onChange} className={n <= value ? 'on' : ''} onClick={() => onChange?.(n)}>
          ★
        </button>
      ))}
    </div>
  )
}
