import { Component, type ErrorInfo, type ReactNode } from 'react'

type Props = { children: ReactNode }
type State = { error: Error | null }

/** Keeps a rendering failure inside the current route instead of blanking the app shell. */
export class RouteErrorBoundary extends Component<Props, State> {
  state: State = { error: null }

  static getDerivedStateFromError(error: Error): State {
    return { error }
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    console.error('Route rendering failed', error, info.componentStack)
  }

  render() {
    if (this.state.error) {
      return <div className="page-content"><div className="empty-state" role="alert">
        <strong>This section could not be displayed.</strong>
        <p>{this.state.error.message || 'An unexpected rendering error occurred.'}</p>
        <button className="button-secondary" onClick={() => this.setState({ error: null })}>Try again</button>
      </div></div>
    }
    return this.props.children
  }
}
