import { Editor } from '@tiptap/core'
import Highlight from '@tiptap/extension-highlight'
import Image from '@tiptap/extension-image'
import Link from '@tiptap/extension-link'
import { TableKit } from '@tiptap/extension-table'
import { Color, TextStyle } from '@tiptap/extension-text-style'
import Underline from '@tiptap/extension-underline'
import StarterKit from '@tiptap/starter-kit'
import './style.css'

let editor
let lastSelectionPayload = ''
let lastSelectionBookmark
let selectedImageElement
let selectedImagePosition
let imageToolbar

const notifyNative = (method, params) => {
  if (window.kmpJsBridge?.callNative) {
    window.kmpJsBridge.callNative(method, JSON.stringify(params), null)
  }
}

window.mountReviewEditor = (initialHtml) => {
  editor?.destroy()
  imageToolbar?.remove()
  lastSelectionPayload = ''
  lastSelectionBookmark = undefined
  selectedImageElement = null
  selectedImagePosition = undefined
  const editorElement = document.querySelector('#editor')
  editor = new Editor({
    element: editorElement,
    content: initialHtml || '<p></p>',
    extensions: [
      StarterKit,
      Underline,
      Link.configure({ openOnClick: false, autolink: true, linkOnPaste: true }),
      TextStyle,
      Color,
      Highlight.configure({ multicolor: true }),
      TableKit.configure({ table: { resizable: true } }),
      Image.configure({
        allowBase64: true,
        resize: {
          enabled: true,
          directions: ['top', 'bottom', 'left', 'right'],
          minWidth: 80,
          minHeight: 50,
          alwaysPreserveAspectRatio: true,
        },
      }),
    ],
    editorProps: {
      attributes: {
        class: 'review-document',
        spellcheck: 'true',
        'aria-label': 'Review content',
      },
      handleDOMEvents: {
        pointerdown: (view, event) => {
          const target = event.target
          if (!(target instanceof Element)) return false
          const imageElement = target.closest('img')
          if (!imageElement || !view.dom.contains(imageElement)) return false
          const imagePosition = view.posAtDOM(imageElement, 0)
          if (imagePosition < 0) return false
          editor.chain().focus().setNodeSelection(imagePosition).run()
          event.preventDefault()
          return true
        },
      },
      handleClickOn: (view, _position, node, nodePosition) => {
        if (node.type.name !== 'image') return false
        editor.commands.setNodeSelection(nodePosition)
        return true
      },
    },
    onSelectionUpdate: () => {
      lastSelectionBookmark = editor.state.selection.getBookmark()
      emitSelectionChanged()
      updateImageToolbar()
    },
    onUpdate: () => {
      lastSelectionBookmark = editor.state.selection.getBookmark()
      emitSelectionChanged()
    },
    onBlur: ({ editor: currentEditor }) => {
      lastSelectionBookmark = currentEditor.state.selection.getBookmark()
    },
  })
  createImageToolbar(editorElement)
}

function emitSelectionChanged() {
  if (!editor) return
  const payload = JSON.stringify({
    bold: editor.isActive('bold'),
    italic: editor.isActive('italic'),
    underline: editor.isActive('underline'),
    strike: editor.isActive('strike'),
    link: editor.isActive('link'),
    bulletList: editor.isActive('bulletList'),
    orderedList: editor.isActive('orderedList'),
    blockquote: editor.isActive('blockquote'),
    heading1: editor.isActive('heading', { level: 1 }),
    heading2: editor.isActive('heading', { level: 2 }),
    heading3: editor.isActive('heading', { level: 3 }),
    imageSelected: editor.isActive('image'),
    tableSelected: editor.isActive('table'),
  })
  if (payload !== lastSelectionPayload) {
    lastSelectionPayload = payload
    notifyNative('reviewSelectionChanged', JSON.parse(payload))
  }
}

function createImageToolbar(editorElement) {
  imageToolbar = document.createElement('div')
  imageToolbar.className = 'review-image-toolbar'
  imageToolbar.innerHTML = `
    <button type="button" data-action="view">Full view</button>
    <button type="button" data-action="smaller" aria-label="Make image smaller">−</button>
    <button type="button" data-action="small">Small</button>
    <button type="button" data-action="medium">Medium</button>
    <button type="button" data-action="large">Large</button>
    <button type="button" data-action="larger" aria-label="Make image larger">+</button>
  `
  imageToolbar.addEventListener('pointerdown', (event) => event.preventDefault())
  imageToolbar.addEventListener('click', (event) => {
    const action = event.target.closest('button')?.dataset.action
    const selection = editor?.state.selection
    if (!action || !selection?.node || selection.node.type.name !== 'image') return

    if (action === 'view') {
      notifyNative('reviewImageOpen', { src: selection.node.attrs.src || '' })
      return
    }

    const editorWidth = Math.max(80, editor.view.dom.clientWidth)
    const nodeView = editor.view.nodeDOM(selectedImagePosition)
    const imageElement = nodeView?.matches?.('img') ? nodeView : nodeView?.querySelector?.('img')
    if (!imageElement) return
    if (action === 'small' || action === 'medium' || action === 'large') {
      const ratio = { small: 0.3, medium: 0.6, large: 1 }[action]
      applyImageWidth(imageElement, Math.round(editorWidth * ratio))
      return
    }

    const currentWidth = Number(selection.node.attrs.width) ||
      imageElement.getBoundingClientRect().width || editorWidth * 0.6
    const step = Math.max(40, Math.round(editorWidth * 0.1))
    const nextWidth = action === 'larger'
      ? Math.min(editorWidth, currentWidth + step)
      : Math.max(80, currentWidth - step)
    applyImageWidth(imageElement, Math.round(nextWidth))
  })
  document.body.appendChild(imageToolbar)

  document.addEventListener('click', (event) => {
    if (imageToolbar.contains(event.target) || editorElement.contains(event.target)) return
    selectedImageElement = null
    imageToolbar.style.display = 'none'
  })
  window.addEventListener('scroll', updateImageToolbar, true)
  window.addEventListener('resize', updateImageToolbar)
}

function updateImageToolbar() {
  if (!imageToolbar || !editor) return
  const selection = editor.state.selection
  if (!selection.node || selection.node.type.name !== 'image') {
    imageToolbar.style.display = 'none'
    selectedImageElement = null
    selectedImagePosition = undefined
    return
  }

  selectedImagePosition = selection.from
  const nodeElement = editor.view.nodeDOM(selection.from)
  selectedImageElement = nodeElement?.matches?.('img')
    ? nodeElement
    : nodeElement?.querySelector?.('img')
  if (!selectedImageElement) {
    imageToolbar.style.display = 'none'
    return
  }

  const rect = selectedImageElement.getBoundingClientRect()
  imageToolbar.style.display = 'flex'
  const toolbarRect = imageToolbar.getBoundingClientRect()
  const left = Math.max(8, Math.min(
    rect.left + rect.width / 2 - toolbarRect.width / 2,
    window.innerWidth - toolbarRect.width - 8,
  ))
  const top = rect.top >= toolbarRect.height + 12
    ? rect.top - toolbarRect.height - 8
    : Math.min(window.innerHeight - toolbarRect.height - 8, rect.bottom + 8)
  imageToolbar.style.left = `${left}px`
  imageToolbar.style.top = `${Math.max(8, top)}px`
}

function applyImageWidth(imageElement, width) {
  const clampedWidth = Math.max(80, Math.round(width))
  imageElement.style.width = `${clampedWidth}px`
  imageElement.style.height = 'auto'
  editor.chain()
    .setNodeSelection(selectedImagePosition)
    .updateAttributes('image', { width: clampedWidth, height: null })
    .run()
  selectedImageElement = imageElement
  requestAnimationFrame(updateImageToolbar)
}

window.setReviewEditorZoom = (zoomPercent) => {
  const editorElement = document.querySelector('#editor')
  if (editorElement) {
    const zoom = Math.max(50, Math.min(200, zoomPercent))
    const scale = zoom / 100
    editorElement.style.width = `${zoom}%`
    editorElement.style.marginLeft = 'auto'
    editorElement.style.marginRight = 'auto'
    editorElement.style.fontSize = `${16 * scale}px`
    editorElement.style.padding = `${18 * scale}px ${22 * scale}px ${40 * scale}px`
  }
}

window.reviewEditorCommand = (command, value) => {
  if (!editor) return false
  const selectionBookmark = lastSelectionBookmark
  if (selectionBookmark) {
    try {
      const restoredSelection = selectionBookmark.resolve(editor.state.doc)
      editor.view.dispatch(editor.state.tr.setSelection(restoredSelection))
    } catch {
      lastSelectionBookmark = undefined
    }
  }
  const chain = editor.chain().focus()
  switch (command) {
    case 'bold': chain.toggleBold().run(); break
    case 'italic': chain.toggleItalic().run(); break
    case 'underline': chain.toggleUnderline().run(); break
    case 'strike': chain.toggleStrike().run(); break
    case 'heading1': chain.toggleHeading({ level: 1 }).run(); break
    case 'heading2': chain.toggleHeading({ level: 2 }).run(); break
    case 'heading3': chain.toggleHeading({ level: 3 }).run(); break
    case 'quote': chain.toggleBlockquote().run(); break
    case 'bulletList': chain.toggleBulletList().run(); break
    case 'orderedList': chain.toggleOrderedList().run(); break
    case 'highlight': chain.setHighlight({ color: value || '#ffeb3b' }).run(); break
    case 'color': chain.setColor(value || '#1e293b').run(); break
    case 'link': {
      if (!value) {
        chain.extendMarkRange('link').unsetLink().run()
        break
      }
      let href = value
      let title = ''
      if (typeof value === 'string' && value.trim().startsWith('{')) {
        try {
          const parsed = JSON.parse(value)
          href = parsed.href || ''
          title = parsed.title || ''
        } catch {}
      }
      if (!href) {
        chain.extendMarkRange('link').unsetLink().run()
        break
      }
      const linkAttrs = { href }
      const trimmedTitle = title.trim()
      if (trimmedTitle) {
        if (editor.isActive('link') && editor.state.selection.empty) {
          chain.extendMarkRange('link')
        }
        chain.insertContent({
          type: 'text',
          text: trimmedTitle,
          marks: [{ type: 'link', attrs: linkAttrs }],
        }).run()
      } else if (!editor.state.selection.empty || editor.isActive('link')) {
        chain.extendMarkRange('link').setLink(linkAttrs).run()
      } else {
        chain.insertContent({
          type: 'text',
          text: href,
          marks: [{ type: 'link', attrs: linkAttrs }],
        }).run()
      }
      break
    }
    case 'table':
      if (value === '2x2') chain.insertTable({ rows: 2, cols: 2, withHeaderRow: true }).run()
      else if (value === '3x3') chain.insertTable({ rows: 3, cols: 3, withHeaderRow: true }).run()
      else chain.insertTable({ rows: 3, cols: 3, withHeaderRow: true }).run()
      break
    case 'addRow':
      chain.addRowAfter().run()
      break
    case 'addColumn':
      chain.addColumnAfter().run()
      break
    case 'deleteRow':
      chain.deleteRow().run()
      break
    case 'deleteColumn':
      chain.deleteColumn().run()
      break
    case 'deleteTable':
      chain.deleteTable().run()
      break
    case 'clear':
      chain.unsetAllMarks().clearNodes().run()
      break
    case 'imageSize': {
      const widths = { small: 0.3, medium: 0.6, large: 1 }
      if (!editor.isActive('image') || !widths[value]) return false
      chain.updateAttributes('image', {
        width: Math.round(editor.view.dom.clientWidth * widths[value]),
        height: null,
      }).run()
      break
    }
    default: return false
  }
  lastSelectionBookmark = editor.state.selection.getBookmark()
  emitSelectionChanged()
  return true
}

window.getReviewLinkContext = () => {
  if (!editor) return JSON.stringify({ href: '', title: '' })
  const selectionBookmark = lastSelectionBookmark
  if (selectionBookmark) {
    try {
      const restoredSelection = selectionBookmark.resolve(editor.state.doc)
      editor.view.dispatch(editor.state.tr.setSelection(restoredSelection))
    } catch {
      lastSelectionBookmark = undefined
    }
  }
  const href = editor.getAttributes('link')?.href || ''
  let { from, to, empty } = editor.state.selection
  if (empty && editor.isActive('link')) {
    editor.commands.extendMarkRange('link')
    ;({ from, to, empty } = editor.state.selection)
    lastSelectionBookmark = editor.state.selection.getBookmark()
  }
  const title = empty ? '' : editor.state.doc.textBetween(from, to, ' ')
  return JSON.stringify({ href, title })
}

window.insertReviewImage = (src, alt) => {
  if (!editor || !src) return
  editor.chain().focus().setImage({ src, alt: alt || 'Review image' }).run()
}

window.getReviewHtml = () => editor?.getHTML() || '<p></p>'
