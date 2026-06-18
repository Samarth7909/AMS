export default function Notice({ type, children }) {
  if (!children) return null
  return <div className={`notice ${type}`}>{children}</div>
}
