package com.punk.boredom

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.TextView

class CustomAdapter(
    context: Context,
    private val dataSet: List<DataModel>,
    private val actionTextResId: Int,
    private val onAction: (DataModel) -> Unit
) : ArrayAdapter<DataModel>(context, R.layout.raw_item, dataSet) {

    private class ViewHolder {
        lateinit var txtName: TextView
        lateinit var txtPackage: TextView
        lateinit var actionButton: Button
    }

    override fun getCount(): Int {
        return dataSet.size
    }

    override fun getItem(position: Int): DataModel {
        return dataSet[position]
    }

    override fun getView(
        position: Int,
        convertView: View?,
        parent: ViewGroup
    ): View {
        val viewHolder: ViewHolder
        val rowView: View
        if (convertView == null) {
            viewHolder = ViewHolder()
            val inflatedView =
                LayoutInflater.from(parent.context).inflate(R.layout.raw_item, parent, false)
            viewHolder.txtName = inflatedView.findViewById(R.id.txtName)
            viewHolder.txtPackage = inflatedView.findViewById(R.id.txtPackage)
            viewHolder.actionButton = inflatedView.findViewById(R.id.actionButton)
            rowView = inflatedView
            inflatedView.tag = viewHolder
        } else {
            viewHolder = convertView.tag as ViewHolder
            rowView = convertView
        }

        val item: DataModel = getItem(position)
        viewHolder.txtName.text = item.name
        viewHolder.txtPackage.text = item.packageName
        viewHolder.actionButton.text = context.getString(actionTextResId)
        viewHolder.actionButton.setOnClickListener {
            onAction(item)
        }
        return rowView
    }
}
